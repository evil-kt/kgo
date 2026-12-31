// Cache the K2 result only. Rebuild the native graph and run Go's regular
// action planner even on a hit: Go-only edits can change imports and SCCs.
package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
)

type kotlinResult struct {
	Trees       [][]byte
	API         [][]byte
	Immutable   [][]byte
	Tests       []bool
	Diagnostics []byte
}

// Paths are significant for source positions. The declaration stubs capture
// the Go ABI visible to K2. A Go function body is not an input to K2.
func kotlinKey(lib string, units []*kotlinUnit) ([32]byte, error) {
	h := sha256.New()
	exe, err := os.Executable()
	if err != nil {
		return [32]byte{}, err
	}
	self, err := fileHash(exe)
	if err != nil {
		return [32]byte{}, err
	}
	fmt.Fprintf(h, "kgo/v3 %x %d %d %q %q %q %q %q %t %q %q %q %q\n", self, protocol.Version, protocol.IR, request.Target, request.OS, request.Arch, request.SDK, request.Compiler, request.Cgo, request.Tags, request.ToolTags, request.ReleaseTags, goStructMarker)
	// A new extension can take precedence over a less specific one at
	// the same call site, with the same Kotlin and Go source files.
	fmt.Fprintf(h, "coroutines-api %q\n", os.Getenv("KGO_COROUTINES_API"))
	extensionCandidate := false
	for _, u := range units {
		fmt.Fprintf(h, "unit %q %q %q %x\n", u.path, u.name, u.pkg, sha256.Sum256(u.stubs))
		fmt.Fprintf(h, "publish %t projection %t %x\n", u.publish, u.qualifier, sha256.Sum256(u.model))
		for _, f := range u.headers {
			fmt.Fprintf(h, "header %q %x\n", f.name, sha256.Sum256(f.data))
		}
		for _, path := range u.kt {
			data, err := sourceBytes(path)
			if err != nil {
				return [32]byte{}, err
			}
			extensionCandidate = extensionCandidate || bytes.Contains(data, []byte("gokotlin"))
			fmt.Fprintf(h, "source %q %x\n", path, sha256.Sum256(data))
		}
	}
	// Only the compiler decides which parsed imports select an extension.
	// The conservative prefilter avoids hashing another binary on a normal build.
	if extensionCandidate {
		digest, e := fileHash(filepath.Join(filepath.Dir(exe), "kgo-bind"))
		if e != nil && !os.IsNotExist(e) {
			return [32]byte{}, e
		}
		fmt.Fprintf(h, "binder %x\n", digest)
	}
	entries, err := os.ReadDir(lib)
	if err != nil {
		return [32]byte{}, err
	}
	for _, e := range entries {
		if !strings.HasSuffix(e.Name(), ".jar") {
			continue
		}
		digest, err := fileHash(filepath.Join(lib, e.Name()))
		if err != nil {
			return [32]byte{}, err
		}
		fmt.Fprintf(h, "jar %q %x\n", e.Name(), digest)
	}
	return [32]byte(h.Sum(nil)), nil
}

func engineCommand(lib, entry string, args []string) (*exec.Cmd, error) {
	if !filepath.IsAbs(lib) {
		return nil, fmt.Errorf("KGO_ENGINE must be an absolute path")
	}
	opts := []string{"-XX:ActiveProcessorCount=4", "-Xmx1800m", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow", "-cp", filepath.Join(lib, "*"), entry}
	self, err := os.Executable()
	if err != nil {
		return nil, err
	}
	j := exec.Command("java", append(opts, args...)...)
	j.Env = append(os.Environ(), "KGO_EXTENSION_BIND="+filepath.Join(filepath.Dir(self), "kgo-bind"),
		"KGO_EXTENSION_SDK="+targetContext.GOROOT, "KGO_EXTENSION_TAGS="+strings.Join(targetContext.BuildTags, ","),
		"GOOS="+targetContext.GOOS, "GOARCH="+targetContext.GOARCH, "CGO_ENABLED="+map[bool]string{true: "1", false: "0"}[targetContext.CgoEnabled])
	return j, nil
}

// The compiler writes warnings and optional tracing to the same stream.
// Only stable diagnostics belong to a cache entry. A later plain build
// must never replay the tracing requested by an earlier invocation.
func cacheDiagnostics(log []byte) []byte {
	if !bytes.Contains(log, []byte("kgo: ")) {
		return log
	}
	var out bytes.Buffer
	for _, line := range bytes.SplitAfter(log, []byte("\n")) {
		if !bytes.HasPrefix(line, []byte("kgo: ")) {
			out.Write(line)
		}
	}
	return out.Bytes()
}

func compileKotlin(lib string, units []*kotlinUnit, jobs []string) error {
	useCache := !request.Rebuild && os.Getenv("KGO_NOCACHE") != "1" && os.Getenv("KGO_DUMP_IR") != "1" && os.Getenv("KGO_DUMP_AST") != "1" && os.Getenv("KGO_PRINT_PROJECTION") != "1"
	trace := os.Getenv("KGO_TRACE") == "1"
	if !filepath.IsAbs(lib) {
		return fmt.Errorf("KGO_ENGINE must be an absolute path")
	}
	var key [32]byte
	var paths []string
	// Reconstruct destinations from this invocation only, never cached paths.
	for _, u := range units {
		if len(u.kt) == 0 {
			continue
		}
		if err := os.MkdirAll(u.gen, 0700); err != nil {
			return err
		}
		for _, file := range u.kt {
			base := strings.TrimSuffix(filepath.Base(file), ".kt")
			paths = append(paths, filepath.Join(u.gen, base+".bir"))
		}
	}
	if useCache {
		var err error
		key, err = kotlinKey(lib, units)
		if err != nil {
			return err
		}
		if raw, e := cacheRead(key); e == nil {
			var result kotlinResult
			if json.Unmarshal(raw, &result) == nil && len(result.Trees) == len(paths) && len(result.Tests) == len(paths) && len(result.API) == len(paths) && len(result.Immutable) == len(paths) && validTrees(result.Trees) {
				for i, path := range paths {
					if len(result.Immutable[i]) > 0 {
						if err := os.WriteFile(path+".vals", result.Immutable[i], 0600); err != nil {
							return err
						}
					}
					if len(result.API[i]) > 0 {
						if err := os.WriteFile(path+".api", result.API[i], 0600); err != nil {
							return err
						}
					}
					if result.Tests[i] {
						if err := os.WriteFile(path+".test", nil, 0600); err != nil {
							return err
						}
					}
					if err := os.WriteFile(path, result.Trees[i], 0600); err != nil {
						return err
					}
				}
				if trace {
					fmt.Fprintln(os.Stderr, "kgo: K2 cache hit")
				}
				os.Stderr.Write(result.Diagnostics)
				return nil
			}
		}
	}
	if trace {
		fmt.Fprintln(os.Stderr, "kgo: starting K2")
	}
	j, err := engineCommand(lib, "kgo.JointKt", jobs)
	if err != nil {
		return err
	}
	var diagnostics bytes.Buffer
	j.Stdout = &diagnostics
	j.Stderr = &diagnostics
	err = j.Run()
	os.Stderr.Write(diagnostics.Bytes())
	if err != nil {
		return fmt.Errorf("Kotlin compiler: %w", err)
	}
	// Don't publish a result if an editor changed its input while K2 ran.
	if useCache {
		current, err := kotlinKey(lib, units)
		if err != nil {
			return err
		}
		if current != key {
			return fmt.Errorf("Kotlin sources, projections or compiler changed during compilation, please retry")
		}
		if bytes.Contains(diagnostics.Bytes(), []byte(filepath.Dir(jobs[1]))) {
			return nil
		}
		result := kotlinResult{Diagnostics: cacheDiagnostics(diagnostics.Bytes())}
		for _, path := range paths {
			raw, e := os.ReadFile(path)
			if e != nil {
				return e
			}
			if _, err := protocol.ParseUnit(raw); err != nil {
				return err
			}
			result.Trees = append(result.Trees, raw)
			test, err := testUnit(path)
			if err != nil {
				return err
			}
			result.Tests = append(result.Tests, test)
			api, e := os.ReadFile(path + ".api")
			if e != nil && !os.IsNotExist(e) {
				return e
			}
			result.API = append(result.API, api)
			immutable, e := os.ReadFile(path + ".vals")
			if e != nil && !os.IsNotExist(e) {
				return e
			}
			result.Immutable = append(result.Immutable, immutable)
		}
		raw, e := json.Marshal(result)
		if e != nil {
			return e
		}
		if e = cacheWrite(key, raw); e != nil && trace {
			fmt.Fprintf(os.Stderr, "kgo: cannot save K2 result: %v\n", e)
		}
	}
	return nil
}

func fileHash(path string) ([32]byte, error) {
	f, e := os.Open(path)
	if e != nil {
		return [32]byte{}, e
	}
	defer f.Close()
	h := sha256.New()
	if _, e = io.Copy(h, f); e != nil {
		return [32]byte{}, e
	}
	return [32]byte(h.Sum(nil)), nil
}

func validTrees(trees [][]byte) bool {
	for _, tree := range trees {
		if _, err := protocol.ParseUnit(tree); err != nil {
			return false
		}
	}
	return true
}

func cachePath(key [32]byte) (string, error) {
	base := os.Getenv("KGO_CACHE")
	if base == "" {
		user, err := os.UserCacheDir()
		if err != nil {
			return "", err
		}
		base = filepath.Join(user, "kotlin-go")
	}
	return filepath.Join(base, "joint-v3", fmt.Sprintf("%x", key)), nil
}
func cacheRead(key [32]byte) ([]byte, error) {
	filename, err := cachePath(key)
	if err != nil {
		return nil, err
	}
	raw, err := os.ReadFile(filename)
	if err != nil {
		return nil, err
	}
	if len(raw) < 32 || sha256.Sum256(raw[32:]) != [32]byte(raw[:32]) {
		return nil, fmt.Errorf("cache checksum")
	}
	return raw[32:], nil
}
func cacheWrite(key [32]byte, data []byte) error {
	filename, err := cachePath(key)
	if err != nil {
		return err
	}
	dir := filepath.Dir(filename)
	if err = os.MkdirAll(dir, 0700); err != nil {
		return err
	}
	file, err := os.CreateTemp(dir, "pending-*")
	if err != nil {
		return err
	}
	defer os.Remove(file.Name())
	sum := sha256.Sum256(data)
	_, err = file.Write(sum[:])
	if err == nil {
		_, err = file.Write(data)
	}
	closeErr := file.Close()
	if err != nil {
		return err
	}
	if closeErr != nil {
		return closeErr
	}
	return os.Rename(file.Name(), filename)
}
