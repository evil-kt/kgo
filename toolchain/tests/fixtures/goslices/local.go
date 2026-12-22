package main

func nested(v [][]string) [][]string               { return v }
func localMap() map[string][]string                { return map[string][]string{"a": {"b"}} }
func localPtr() *[]string                          { var s []string; return &s }
func rowsAlias(rows [][]string, row []string) bool { return &rows[0][0] == &row[0] }

type LocalTable struct {
	Name    string
	Columns []string
	Data    [][]string
	Count   int32
}
type LocalLabels []string

func (l LocalLabels) Head() string   { return l[0] }
func localLabels() LocalLabels       { return LocalLabels{"local", "test"} }
func localFirst(v LocalTable) string { return v.Data[0][0] }

func sameWords(xs []string) []string { return xs }
