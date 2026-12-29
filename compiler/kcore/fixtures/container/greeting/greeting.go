package greeting

func Welcome(name string) string { return "hello " + name }
func Sum(a, b int) int           { return a + b }

type Row struct {
	Count int
	Label string
}

func Words() []string             { return []string{"hello", "go"} }
func Rows() []Row                 { return []Row{{1, "initial"}} }
func Parse(s string) (int, error) { return len(s), nil }
func Find() *Row                  { return nil }
func Names() map[string]int       { return map[string]int{"a": 3} }
