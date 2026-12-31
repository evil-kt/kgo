package main

import (
	"io"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestTextService(t *testing.T) {
	// Exercise the *fiber.App returned by Kotlin through Fiber's own transport.
	app := TextService()
	for _, tc := range []struct {
		name, method, path, body string
		status                   int
		want                     string
	}{
		{"default", "GET", "/v1/greet/Kotlin", "", 200, `{"message":"Hello, Kotlin!"}`},
		{"query", "GET", "/v1/greet/Go?prefix=Hi", "", 200, `{"message":"Hi, Go!"}`},
		{"words", "POST", "/v1/analyze", `{"text":" Kotlin  Go\tGO "}`, 200, `{"words":3,"unique":2,"longest":"kotlin"}`},
		{"unicode", "POST", "/v1/analyze", `{"text":"你好 世界 你好"}`, 200, `{"words":3,"unique":2,"longest":"你好"}`},
		{"bad-json", "POST", "/v1/analyze", "{", 400, `{"error":"invalid_json"}`},
		{"empty", "POST", "/v1/analyze", `{"text":"   "}`, 422, `{"error":"empty_text"}`},
	} {
		t.Run(tc.name, func(t *testing.T) {
			req := httptest.NewRequest(tc.method, tc.path, strings.NewReader(tc.body))
			req.Header.Set("Content-Type", "application/json")
			res, err := app.Test(req)
			if err != nil {
				t.Fatal(err)
			}
			defer res.Body.Close()
			data, err := io.ReadAll(res.Body)
			if err != nil {
				t.Fatal(err)
			}
			if res.Header.Get("X-Service") != "text" || !strings.HasPrefix(res.Header.Get("Content-Type"), "application/json") {
				t.Fatalf("headers: %v", res.Header)
			}
			if res.StatusCode != tc.status || string(data) != tc.want {
				t.Fatalf("got %d %s, want %d %s", res.StatusCode, data, tc.status, tc.want)
			}
		})
	}
}
