package main

import (
	"fmt"
	"strings"
)

func main() {
	fmt.Println(Decode("6ba7b810-9dad-11d1-80b4-00c04fd430c8"))
	u := OpenUrl("https://original.example/page")
	copy := WithHost(*u, "copy.example")
	ChangeHost(u, "pointer.example")
	fmt.Println(copy.Host, u.Host)
	fmt.Println(ReadChunk(strings.NewReader("Kotlin/Go")))
}
