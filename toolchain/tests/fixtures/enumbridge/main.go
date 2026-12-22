package main

import (
	"fmt"
	"local.example/enums/flags"
)

func main() {
	fmt.Println(flags.Count())
	const native = flags.FlagRed
	fmt.Println(native.Score(), flags.Count())
	fmt.Println(LoadAll(), Match(flags.FlagBlue), flags.Count())
}
