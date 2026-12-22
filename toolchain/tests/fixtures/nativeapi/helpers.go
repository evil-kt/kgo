package main

import "errors"

var incomplete = errors.New("incomplete")

func touch(value []byte) []byte    { value[0] = 7; return value }
func readPartial() ([]byte, error) { return []byte("part"), incomplete }
func isPartial(err error) bool     { return errors.Is(err, incomplete) }
func partial() (int, error)        { return 31, incomplete }
