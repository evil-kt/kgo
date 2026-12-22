package main

import (
	"fmt"
	"lab.local/check/heads"
	"lab.local/check/tails"
)

func main() { fmt.Println(heads.Depth(heads.NewHead(tails.NewTail(heads.NewHead(nil))))) }
