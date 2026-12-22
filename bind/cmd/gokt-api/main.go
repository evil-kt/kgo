// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

// Command gokt-api writes and checks api.txt, the exported Go surface of a gokotlin library.
package main

import (
	"os"

	"github.com/evil-kt/kgo/bind/internal/api"
)

func main() {
	os.Exit(api.Run(os.Args[1:], os.Environ(), os.Stdout, os.Stderr))
}
