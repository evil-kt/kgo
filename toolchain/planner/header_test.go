package main

import (
	"maps"
	"testing"
)

func TestKotlinFileHeader(t *testing.T) {
	cases := []struct {
		name, source, pkg string
		imports           map[string]bool
	}{
		{"leading comments", "\ufeff/*\n/* nested */\n*/ package example.app // ok\nimport go.net.http.*", "example.app", map[string]bool{"net.http": true}},
		{"multiline file annotation", `@file:OptIn(
            kotlin.ExperimentalStdlibApi::class,
            /* import go.false.path.* */ kotlin.ExperimentalUnsignedTypes::class
        )
        @file:Suppress(")]")
        package library
        import go.fmt.println as show
        val later = "import go.false.package.*"`, "library", map[string]bool{"fmt": true}},
		{"annotation group", `@file:[
          Suppress(
            ")]", // )
            "value ${example(")]")}"
          )
          Marker
        ]
        package widget; import go.os.*; import go.strings.*
        class Ignore`, "widget", map[string]bool{"os": true, "strings": true}},
		{"raw strings", "@file:Label(\"\"\"))\npackage bad\nimport go.bad.*\n\"\"\")\npackage real\nimport go.bytes.*", "real", map[string]bool{"bytes": true}},
		{"declaration ends header", "package main\nval text = \"\"\"\nimport go.bad.*\n\"\"\"", "main", map[string]bool{}},
		{"unterminated", "@file:OptIn(\nimport go.bad.*", "", map[string]bool{}},
		{"comment in annotation", "@file: /* nested /* token */ */ Label(\")\")\npackage nice\nimport go.os.* /* x */", "nice", map[string]bool{"os": true}},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			imports := map[string]bool{}
			if pkg := kotlinHeader([]byte(tc.source), imports); pkg != tc.pkg || !maps.Equal(imports, tc.imports) {
				t.Fatalf("package %q, imports %v", pkg, imports)
			}
		})
	}
}
