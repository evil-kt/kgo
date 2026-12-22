package main

import (
	"fmt"

	"demo.local/scores/score"
)

func main() {
	fmt.Printf("%s, Go %d\n", Summary(40), score.Total(40, 2))
}
