// Package peer implements an AmiGo-to-AmiGo convention. It has no
// dependency on the host and does not perform AST registration or emission.
package peer

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"time"
)

type Service struct {
	Versions  []int    `json:"versions"`
	Transport string   `json:"transport"`
	Program   string   `json:"program"`
	Args      []string `json:"args,omitempty"`
}

type Endpoint struct {
	ID        string
	Directory string
	Service   string
	Version   int
	spec      Service
}

// Discover ignores unrelated metadata. An advertised service can be used
// only at a version supported by both parties. Do not guess or silently
// downgrade after making a call.
func Discover(id, dir string, metadata json.RawMessage, service string, supported ...int) (*Endpoint, error) {
	var obj map[string]json.RawMessage
	if json.Unmarshal(metadata, &obj) != nil || obj["services"] == nil {
		return nil, nil
	}
	var services map[string]json.RawMessage
	if err := json.Unmarshal(obj["services"], &services); err != nil {
		return nil, fmt.Errorf("%s: invalid service directory", id)
	}
	entry, ok := services[service]
	if !ok {
		return nil, nil
	}
	var spec Service
	if err := json.Unmarshal(entry, &spec); err != nil {
		return nil, fmt.Errorf("%s/%s: %w", id, service, err)
	}
	if spec.Transport != "stdio" || !filepath.IsAbs(dir) || !filepath.IsLocal(spec.Program) || spec.Program == "." {
		return nil, fmt.Errorf("%s/%s: unsupported endpoint", id, service)
	}
	offer, err := parseFields(obj)
	if err != nil {
		return nil, fmt.Errorf("%s: %w", id, err)
	}
	highest, err := offer.serviceVersion(service, spec.Versions, supported)
	if err != nil {
		return nil, fmt.Errorf("%s/%s: %w", id, service, err)
	}
	return &Endpoint{ID: id, Directory: dir, Service: service, Version: highest, spec: spec}, nil
}

type Envelope struct {
	Caller  string          `json:"caller"`
	Callee  string          `json:"callee"`
	Service string          `json:"service"`
	Version int             `json:"version"`
	Data    json.RawMessage `json:"data"`
}

const MaxReply = 4 << 20

// Call is synchronous but independent of the other AmiGo's main callback.
// Query commands are leaf processes. They must never start a second query.
func (ep Endpoint) Call(ctx context.Context, caller string, query any) (json.RawMessage, error) {
	if os.Getenv("AST_PEER_QUERY") != "" || caller == "" || caller == ep.ID {
		return nil, fmt.Errorf("recursive or self query forbidden")
	}
	data, err := json.Marshal(query)
	if err != nil {
		return nil, err
	}
	request := Envelope{Caller: caller, Callee: ep.ID, Service: ep.Service, Version: ep.Version, Data: data}
	raw, err := json.Marshal(request)
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithTimeout(ctx, 5*time.Second)
	defer cancel()
	cmd := exec.CommandContext(ctx, filepath.Join(ep.Directory, ep.spec.Program), ep.spec.Args...)
	cmd.Env = append(os.Environ(), "MIXGO_AMIGOS=", "MIXGO_PROVIDERS=", "GO_AST_PROVIDERS=", "GOTOOLCHAIN=local", "AST_PEER_QUERY=1")
	cmd.Stdin = bytes.NewReader(raw)
	cmd.Stderr = os.Stderr
	cmd.WaitDelay = time.Second
	var result limitedOutput
	cmd.Stdout = &result
	if err = cmd.Run(); err != nil {
		if ctx.Err() != nil {
			return nil, ctx.Err()
		}
		return nil, fmt.Errorf("query failed: %w", err)
	}
	var response Envelope
	if err = json.Unmarshal(result.b.Bytes(), &response); err != nil {
		return nil, fmt.Errorf("malformed reply: %w", err)
	}
	if response.Caller != caller || response.Callee != ep.ID || response.Service != ep.Service || response.Version != ep.Version ||
		len(response.Data) == 0 || bytes.Equal(response.Data, []byte("null")) {
		return nil, fmt.Errorf("unexpected peer reply")
	}
	return response.Data, nil
}

type limitedOutput struct{ b bytes.Buffer }

func (out *limitedOutput) Write(p []byte) (int, error) {
	if out.b.Len()+len(p) > MaxReply {
		return 0, io.ErrShortBuffer
	}
	return out.b.Write(p)
}
