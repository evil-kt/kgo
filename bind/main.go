package main

import (
	"os"

	"github.com/evil-kt/kgo/bind/internal/app"
)

func main() {
	os.Exit(app.Run(os.Args[1:], os.Environ(), os.Stderr))
}
