package peer

type Worker struct{ Offset int }

func (w Worker) Text() string   { return "worker" }
func (w *Worker) Add(n int) int { return w.Offset + n }

type Child struct{ Worker }

func Person() *Child { return &Child{Worker{7}} }

type Wrong struct{}

func (Wrong) Add(n string) int { return len(n) }

type Narrow struct{}

func (Narrow) Add(n int32) int32 { return n }

type Named int
type NewName struct{}

func (NewName) Add(n Named) int { return int(n) }
