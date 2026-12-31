package main

import (
	"io"
	"net/http/httptest"
	"testing"
)

func TestGenericParameters(t *testing.T) {
	app := TypedParameters()
	for _, tc := range []struct{ path, header, want string }{
		{"/widths?n=42&enabled=true", "", "ok"},
		{"/items/123?page=42&enabled=true&tag=hello", "2.75", "123:42:true:2.75:hello"},
		{"/items/9", "", "9:1:false:1.5:"},
		{"/items/7?page=xyz&enabled=nope", "bad", "7:1:false:1.5:"},
	} {
		req := httptest.NewRequest("GET", tc.path, nil)
		if tc.header != "" {
			req.Header.Set("X-Weight", tc.header)
		}
		res, err := app.Test(req)
		if err != nil {
			t.Fatal(err)
		}
		b, err := io.ReadAll(res.Body)
		res.Body.Close()
		if err != nil || res.StatusCode != 200 || string(b) != tc.want {
			t.Fatalf("%s: got %d %q (%v), want %q", tc.path, res.StatusCode, b, err, tc.want)
		}
	}
}

func TestPrivateByteSequenceConstraint(t *testing.T) {
	CheckByteSequences()
}
