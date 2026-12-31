package main

import (
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestCatalog(t *testing.T) {
	// Kotlin's catalog() returns the actual *gin.Engine.
	var app http.Handler = Catalog()
	for _, tc := range []struct {
		name, method, path, body string
		status                   int
		want                     string
	}{
		{"price", "GET", "/v1/prices/tea", "", 200, `{"sku":"tea","cents":350}`},
		{"cocoa", "GET", "/v1/prices/cocoa", "", 200, `{"sku":"cocoa","cents":550}`},
		{"missing", "GET", "/v1/prices/not-on-menu", "", 404, `{"error":"unknown_sku"}`},
		{"quote", "POST", "/v1/quotes/coffee", `{"quantity":3}`, 200, `{"sku":"coffee","quantity":3,"total":1350}`},
		{"limit", "POST", "/v1/quotes/tea", `{"quantity":100}`, 200, `{"sku":"tea","quantity":100,"total":35000}`},
		{"bad-json", "POST", "/v1/quotes/tea", "{", 400, `{"error":"invalid_json"}`},
		{"zero", "POST", "/v1/quotes/tea", `{"quantity":0}`, 422, `{"error":"invalid_quantity"}`},
		{"too-many", "POST", "/v1/quotes/tea", `{"quantity":101}`, 422, `{"error":"invalid_quantity"}`},
	} {
		t.Run(tc.name, func(t *testing.T) {
			t.Parallel()
			req := httptest.NewRequest(tc.method, tc.path, strings.NewReader(tc.body))
			req.Header.Set("Content-Type", "application/json")
			w := httptest.NewRecorder()
			app.ServeHTTP(w, req)
			if w.Header().Get("X-Service") != "catalog" || !strings.HasPrefix(w.Header().Get("Content-Type"), "application/json") {
				t.Fatalf("headers: %v", w.Header())
			}
			if w.Code != tc.status || w.Body.String() != tc.want {
				t.Fatalf("got %d %s, want %d %s", w.Code, w.Body, tc.status, tc.want)
			}
		})
	}
}
