package main

import (
	"fmt"

	"example.org/propertybridge/cells"
	"github.com/evil-kt/kgo/rt"
)

func main() {
	// Supply a property with dispatch and extension receivers. A Kotlin
	// source reference to an extension on a class member cannot be spelled
	// as a regular bound property literal.
	table := map[[2]int]int{{3, 4}: 12}
	property := rt.NewProperty2("cell",
		func(row, col int) int { return table[[2]int{row, col}] },
		func(row, col, value int) { table[[2]int{row, col}] = value })
	fmt.Println(cells.Describe(property))
	fmt.Println(cells.ReadCell(property, 3, 4))
	cells.WriteCell(property, 3, 4, 37)
	if table[[2]int{3, 4}] != 37 || len(table) != 1 {
		panic("wrong receiver or storage")
	}
	fmt.Println(cells.AsFunction(property, 3, 4))
	fmt.Println(cells.Widened(property, 3, 4))
}
