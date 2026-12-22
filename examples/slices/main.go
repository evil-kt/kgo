package main

import "fmt"

func main() {
	rows := Records("Ada,42\nBob,7\n")
	fmt.Println(Show(rows))
	fmt.Println(rows[0][0], rows[0][1])
}
