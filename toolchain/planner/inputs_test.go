package main

import (
	"go/build"
	"os"
	"path/filepath"
	"testing"
)

func TestKotlinConstraints(t *testing.T) {
	ctx := build.Default
	ctx.GOOS, ctx.GOARCH, ctx.CgoEnabled = "linux", "amd64", false
	ctx.BuildTags = []string{"feature"}
	ctx.ReleaseTags = []string{"go1.26"}
	for _, test := range []struct {
		file, header string
		selected     bool
	}{
		{"Main.kt", "", true},
		{"Main_windows.kt", "", false},
		{"Main_linux_arm64.kt", "", false},
		{"Main_linux_amd64_test.kt", "", true},
		{"Main.kt", "//go:build feature && linux && !cgo && go1.26", true},
		{"Main.kt", "//go:build !feature || go1.27", false},
		{"Main.kt", "// +build darwin", false},
		{"Main.kt", "//go:build !linux", false},
		{"Main.kt", "/* license */\n//go:build feature", true},
	} {
		selected, err := matchKotlin(ctx, test.file, []byte(test.header+"\n\npackage example\nfun value()=1"))
		if err != nil || selected != test.selected {
			t.Errorf("%+v got %v, %v", test, selected, err)
		}
	}
	if _, err := matchKotlin(ctx, "Fail.kt", []byte("//go:build a &&\n\npackage sample")); err == nil {
		t.Fatal("malformed expression accepted")
	}
}

func TestOverlayInputBoundaries(t *testing.T) {
	root, temp := t.TempDir(), t.TempDir()
	original := sourceFiles
	defer func() { sourceFiles = original }()
	file := filepath.Join(root, "One.kt")
	if err := os.WriteFile(file, []byte("before"), 0600); err != nil {
		t.Fatal(err)
	}
	if err := stageSources(root, temp, map[string]string{"One.kt": "after", "Two.kt": "new"}); err != nil {
		t.Fatal(err)
	}
	if got, e := sourceBytes(file); e != nil || string(got) != "after" {
		t.Fatal("missing overlay", e)
	}
	if got, e := os.ReadFile(file); e != nil || string(got) != "before" {
		t.Fatal("source modified", e)
	}
	if _, err := os.Stat(filepath.Join(root, "Two.kt")); !os.IsNotExist(err) {
		t.Fatal("wrote new file into source root")
	}
	for _, bad := range []string{"../outside.kt", "sub/../outside.kt", "go.mod", "new.go", "/tmp/notmine.kt"} {
		if err := stageSources(root, temp, map[string]string{bad: "x"}); err == nil {
			t.Fatalf("accepted %q", bad)
		}
	}
}
