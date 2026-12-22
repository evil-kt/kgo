package main

import (
	"fmt"
	"pipeline.local/example/stats"
)

func main() {
	report, err := stats.Summarize([]string{"blue:5", "red:8", "blue:7"})
	if err != nil {
		panic(err)
	}
	fmt.Println(report)
}
