package main

import (
	"encoding/json"
	"fmt"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"go/build"
	"io"
	"os"
	"os/exec"
	"path/filepath"
)

var request protocol.Request
var result protocol.Result
var targetContext = build.Default

func main() {
	var err error
	if filepath.Base(os.Args[0]) == "go" {
		err = launch(os.Args[1:])
	} else if len(os.Args) == 2 && os.Args[1] == "bindings" {
		targetContext.GOROOT = protocol.Setting("SDK")
		err = printKotlinBindings(false)
	} else {
		err = emitAST()
	}
	if err != nil {
		if exit, ok := err.(*exec.ExitError); ok && exit.ExitCode() >= 0 {
			os.Exit(exit.ExitCode())
		}
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
}

func emitAST() error {
	data, err := io.ReadAll(io.LimitReader(os.Stdin, 1<<20))
	if err != nil {
		return err
	}
	if err = protocol.Decode(data, &request); err != nil {
		return err
	}
	if err = request.Header.Check(request.Target); err != nil {
		return err
	}
	if request.ID == "" || !filepath.IsAbs(request.Scratch) || !filepath.IsAbs(request.Root) || !filepath.IsAbs(request.SDK) {
		return fmt.Errorf("invalid AmiGo request")
	}
	targetContext.GOROOT = request.SDK
	targetContext.GOOS = request.OS
	targetContext.GOARCH = request.Arch
	targetContext.Compiler = request.Compiler
	targetContext.CgoEnabled = request.Cgo
	targetContext.BuildTags = request.Tags
	targetContext.ToolTags = request.ToolTags
	targetContext.ReleaseTags = request.ReleaseTags
	result = protocol.Result{Header: request.Header, ID: request.ID, Units: []protocol.Injection{}}
	if err = produce(request.Root, request.Scratch); err != nil {
		return err
	}
	return json.NewEncoder(os.Stdout).Encode(result)
}
