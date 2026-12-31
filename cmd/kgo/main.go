// Command kgo is a project tool. Go resolves the selected compiler version;
// setup happens in the user cache, never in the module download directory.
package main

import (
	"encoding/json"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
)

func run() error {
	sdk := runtime.GOROOT()
	goBin := filepath.Join(sdk, "bin", "go")
	modules := exec.Command(goBin, "list", "-m", "-json", "github.com/evil-kt/kgo")
	modules.Stderr = os.Stderr
	modules.Env = append(os.Environ(), "GOTOOLCHAIN=local")
	raw, err := modules.Output()
	if err != nil {
		return err
	}
	var selected struct {
		Dir, Version string
		Replace      *struct{ Version string }
	}
	if err = json.Unmarshal(raw, &selected); err != nil {
		return err
	}
	if !filepath.IsAbs(selected.Dir) {
		return fmt.Errorf("missing kgo module sources; run go mod download github.com/evil-kt/kgo")
	}
	if selected.Replace != nil {
		selected.Version = selected.Replace.Version
	}
	cache, err := os.UserCacheDir()
	if err != nil {
		return err
	}
	if !filepath.IsAbs(cache) {
		return fmt.Errorf("expected an absolute user cache directory")
	}
	args := []string{"-I", "-B", filepath.Join(selected.Dir, "toolchain", "project.py"), sdk, selected.Version, filepath.Join(cache, "kgo", "tools-v1")}
	cmd := exec.Command("python3", append(args, os.Args[1:]...)...)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = os.Stdin, os.Stdout, os.Stderr
	return cmd.Run()
}

func main() {
	if err := run(); err != nil {
		if exit, ok := err.(*exec.ExitError); ok && exit.ExitCode() >= 0 {
			os.Exit(exit.ExitCode())
		}
		fmt.Fprintln(os.Stderr, "kgo:", err)
		os.Exit(1)
	}
}
