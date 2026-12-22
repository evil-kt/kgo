package main

import (
	"example.org/genericcycle/library"
	"example.org/genericcycle/worker"
	"fmt"
)

func main() {
	var box *library.Box[string] = library.NewBox("ok")
	var pair worker.Pair[int, string] = worker.Pack(3, box.Value())
	swap := pair.Swap()
	fmt.Println(library.RunStep(20), library.Keep(swap.Left), swap.Right, worker.Zero[int64](),
		worker.Double(int32(4)), worker.Largest("b", "a", "z"))
}
