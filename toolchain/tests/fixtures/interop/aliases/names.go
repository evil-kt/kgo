package aliases

import "demo.test/interop/base"

type Index = original.Table
type Row = original.Record
type TextReader = original.Reader
type Callback = original.Transform
type Holder[T any] = original.Box[T]
