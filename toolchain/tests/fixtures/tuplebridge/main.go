package main

import (
	"example.org/tuplebridge/values"
	"fmt"
	"github.com/evil-kt/kgo/rt"
)

func main() {
	fmt.Println(VerifyTuples())
	fmt.Println(values.Cached())
	fmt.Println(values.CachedTriple())
	fmt.Println(values.Choose(12, true))
	fmt.Println(values.Choose(12, false))
	record, n := values.FindRecord(false)
	fmt.Println(record == nil, n)
	fmt.Println(values.Dimensions([]string{"a", "b"}))
	a, b, err := values.Checked(-1)
	fmt.Println(a, b == "", err != nil)
	value, status, ok := values.Checked(1)
	fmt.Println(value, status, ok == nil)
	for _, x := range []int{-1, 0, 1} {
		v, n, b, found, err := values.Conditional(x)
		fmt.Println(v == "v", n, b, found, err != nil)
	}

	catalog := values.NewCatalog()
	var supplier values.Supplier = catalog
	fmt.Println(supplier.Current())
	fmt.Println(supplier.Inherited())
	fmt.Println(catalog.Maybe(false))
	name, n, valid, fail := catalog.Guard(true)
	fmt.Println(name, n, valid, fail == nil)
	_, _, _, fail = catalog.Guard(false)
	fmt.Println(fail != nil)
	var parent values.Root = values.NewActual()
	fmt.Println(parent.Current())
	fmt.Println(parent.ViaRoot())
	fmt.Println(values.NewGeneric("key").Read())
	fmt.Println(values.FactoryCurrent())
	fmt.Println(values.FactoryStamp(17))
	fmt.Println(values.Factory_echo(values.NewFactory(), &rt.Pair[int, string]{First: 8, Second: "ok"}))
}
