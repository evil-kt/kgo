package main

import (
	"context"
	"example.org/nativearrays/operations"
	"fmt"
)

func main() {
	values := []string{"a", "b"}
	shared := operations.Decorate(values)
	if &shared[0] != &values[0] {
		panic("array lost caller storage")
	}
	fmt.Println(shared)
	fmt.Println(operations.SizeOrMissing(nil), operations.SizeOrMissing([]string{}))
	number := []int{1, 2}
	operations.Passthrough(number)[0] = 7
	fmt.Println(number)
	_, err := operations.Checked([]string{})
	fmt.Println(err != nil)
	shifted := operations.Shifted(context.Background(), values)
	fmt.Println(shifted)
	fmt.Println(operations.RoundTrip(values))
	fmt.Println(values)
}
