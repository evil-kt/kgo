package main

import (
	"fmt"
	"os"
	"path/filepath"
	"sort"
)

// A component cannot consume its own headers before one round of joint
// inference. This round is private. Its code is never injected. Every module
// is checked again against the other modules' public headers, so internal
// visibility and test isolation remain module-scoped.
func seedGroup(jobs []moduleJob, start int, dir string, exports map[string][]*kotlinUnit) error {
	id := jobs[start].Group
	if id == "" || start > 0 && jobs[start-1].Group == id {
		return nil
	}
	end := start
	members := map[string]bool{}
	for end < len(jobs) && jobs[end].Group == id {
		members[jobs[end].Path] = true
		if jobs[end].Mount != "" && activePlan.VendorMount != "" {
			return fmt.Errorf("Kotlin module cycle: vendored modules need a source workspace (%s)", id)
		}
		end++
	}
	work := filepath.Join(dir, fmt.Sprintf("component%d", start))
	if err := os.Mkdir(work, 0700); err != nil {
		return err
	}
	perModule := map[string][]*kotlinUnit{}
	byPath := map[string]*kotlinUnit{}
	for _, m := range jobs[start:end] {
		job := m
		job.Tests = false
		job.Imports = nil
		for _, dep := range m.Imports {
			if !members[dep] {
				job.Imports = append(job.Imports, dep)
			}
		}
		activeJob = &job
		units, err := preparedUnits(job, exports)
		if err != nil {
			return err
		}
		perModule[m.Path] = units
		for _, u := range units {
			if existing := byPath[u.path]; existing == nil || existing.external && !u.external {
				byPath[u.path] = u
			} else if existing.external && u.external && u.qualifier {
				existing.qualifier = true
			}
		}
	}
	var combined []*kotlinUnit
	for _, u := range byPath {
		combined = append(combined, u)
	}
	sort.Slice(combined, func(i, j int) bool { return combined[i].path < combined[j].path })
	if err := compileUnits(jobs[start].Root, work, combined, true); err != nil {
		return fmt.Errorf("Kotlin module cycle: cannot infer exported signatures for %s: %w", id, err)
	}
	for _, job := range jobs[start:end] {
		api, err := libraryAPI(perModule[job.Path])
		if err != nil {
			return err
		}
		exports[job.Path] = api
	}
	return nil
}
