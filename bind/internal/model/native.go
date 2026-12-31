package model

// NativeInfo extends the portable binding model. References continue to
// use package path, declared name and type arguments, including recursive
// types. A source is identified by its Go declaration within the package.
type NativeInfo struct {
	// Present on supplemental declarations of an incompletely linked
	// mixed package. The Kotlin root package has the empty name.
	KotlinPackage     *string            `json:"kotlinPackage,omitempty"`
	LocalImplementers []LocalImplementer `json:"localImplementers,omitempty"`
	Sources           []Source           `json:"sources"`
	Types             []TypeInfo         `json:"types"`
	// Only type declarations reachable from the selected public signatures.
	// These packages do not bring their globals into scope.
	Dependencies []*Package `json:"dependencies,omitempty"`
}

type Source struct {
	Name      string `json:"name"`
	File      string `json:"file"`
	Line      int    `json:"line"`
	Column    int    `json:"column"`
	Signature string `json:"signature"`
	NonNil    bool   `json:"nonNil,omitempty"`
}

type TypeInfo struct {
	Path           string   `json:"path"`
	Name           string   `json:"name"`
	Kind           string   `json:"kind"`
	Comparable     bool     `json:"comparable"`
	NoCopy         bool     `json:"noCopy,omitempty"`
	ValueMethods   []string `json:"valueMethods,omitempty"`
	PointerMethods []string `json:"pointerMethods,omitempty"`
}

type LocalImplementer struct {
	Interface string `json:"interface"`
	Type      string `json:"type"`
}
