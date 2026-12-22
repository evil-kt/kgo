package main

import (
	"encoding/json"
	"fmt"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"os"
	"path/filepath"
	"strings"
)

// The host invokes an AmiGo synchronously, once per Go action. Context
// stays private to this process. No intermediate declarations cross the
// MixGo protocol or get installed into a dependency's directory.
var activePlan *modulePlan
var activeJob *moduleJob

type sourceAPI struct {
	name string
	data []byte
}

// Read only this compiler run's API products. A dependency contributes
// declarations to analysis and naming, never its Kotlin implementation
// files or its test declarations.
func libraryAPI(units []*kotlinUnit) ([]*kotlinUnit, error) {
	var library []*kotlinUnit
	for _, u := range units {
		if u.external {
			library = append(library, u)
			continue
		}
		if u.pkg == "" {
			continue
		}
		api := &kotlinUnit{external: true, pkg: u.pkg, path: u.path, name: u.name, dir: u.dir, stubs: u.stubs, model: u.model}
		for _, file := range u.kt {
			name := filepath.Base(file)
			path := filepath.Join(u.gen, strings.TrimSuffix(name, ".kt")+".bir")
			test, err := testUnit(path)
			if err != nil {
				return nil, err
			}
			if test {
				continue
			}
			data, err := os.ReadFile(path + ".api")
			if err != nil {
				return nil, fmt.Errorf("reading API of %s: %w (rebuild the Kotlin engine)", file, err)
			}
			api.headers = append(api.headers, sourceAPI{name, data})
		}
		if len(api.headers) > 0 || len(u.gofiles) > 0 {
			library = append(library, api)
		}
	}
	return library, nil
}

func linkUnits(job moduleJob, units []*kotlinUnit, exports map[string][]*kotlinUnit) ([]*kotlinUnit, error) {
	seen := map[string]string{}
	for _, u := range units {
		seen[u.pkg] = u.path
	}
	for _, dep := range job.Imports {
		api, ok := exports[dep]
		if !ok {
			return nil, fmt.Errorf("missing Kotlin module API for %s", dep)
		}
		for _, u := range api {
			if p, ok := seen[u.pkg]; ok {
				if p != u.path {
					return nil, fmt.Errorf("Kotlin package %q supplied by %s and %s", u.pkg, p, u.path)
				}
				continue
			}
			seen[u.pkg] = u.path
			units = append(units, u)
		}
	}
	return units, nil
}

func produce(root, dir string) error {
	var plan modulePlan
	if path := os.Getenv("KGO_MODULE_PLAN"); path != "" {
		b, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		if err = json.Unmarshal(b, &plan); err != nil {
			return err
		}
	} else {
		// Direct MixGo invocation without the Kotlin launcher retains
		// single-module compatibility, including older hosts.
		f, err := readModule(root, "")
		if err != nil {
			return err
		}
		plan.Project = root
		plan.Modules = []moduleJob{{Path: f.Module.Mod.Path, Root: root, Tests: loadTests()}}
	}
	activePlan = &plan
	defer func() { activePlan = nil; activeJob = nil }()
	publish := map[string]bool{}
	for _, job := range plan.Modules {
		for _, p := range job.Imports {
			publish[p] = true
		}
	}
	exports := map[string][]*kotlinUnit{}
	for i, job := range plan.Modules {
		if job.target() != root && !hasModuleSupport() {
			return fmt.Errorf("multiple modules need a MixGo host supporting %s", protocol.FeatureModules)
		}
		activeJob = &job
		if os.Getenv("KGO_TRACE") == "1" {
			fmt.Fprintf(os.Stderr, "kgo: module %s (imports %v, tests %t)\n", job.Path, job.Imports, job.Tests)
		}
		units, err := kotlinPackages(job.Root, job.Path)
		if err != nil {
			return err
		}
		if len(units) == 0 {
			continue
		}
		units, err = linkUnits(job, units, exports)
		if err != nil {
			return err
		}
		work := filepath.Join(dir, fmt.Sprintf("module%d", i))
		if err = os.Mkdir(work, 0700); err != nil {
			return err
		}
		if err = compileUnits(job.Root, work, units, publish[job.Path]); err != nil {
			return fmt.Errorf("module %s: %w", job.Path, err)
		}
		if publish[job.Path] {
			api, err := libraryAPI(units)
			if err != nil {
				return err
			}
			exports[job.Path] = api
		}
		// Keep compiler source positions and cache keys tied to the
		// original module. Only the final Go overlay uses the private
		// mirror. Replaced Go files must match its physical source names.
		if job.Mount != "" {
			for _, u := range units {
				if u.external {
					continue
				}
				rel, err := filepath.Rel(job.Root, u.dir)
				if err != nil || !filepath.IsLocal(rel) {
					return fmt.Errorf("bad package root %s", u.dir)
				}
				u.dir = filepath.Join(job.Mount, rel)
				for i, src := range u.gofiles {
					u.gofiles[i] = filepath.Join(u.dir, filepath.Base(src))
				}
			}
		}
		first := len(result.Units)
		if err = planMixedPackages(job.target(), job.Path, dir, units); err != nil {
			return fmt.Errorf("module %s: %w", job.Path, err)
		}
		if activePlan.VendorMount != "" && job.Mount != "" {
			if err := registerVendorUnits(job, result.Units[first:]); err != nil {
				return err
			}
		}
	}
	return nil
}

func hasModuleSupport() bool {
	for _, f := range request.Features {
		if f == protocol.FeatureModules {
			return true
		}
	}
	return false
}
