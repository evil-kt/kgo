package rt

import "strings"

type KVariance int

const (
	KVarianceInvariant KVariance = iota
	KVarianceIn
	KVarianceOut
)

func (v KVariance) String() string { return [...]string{"INVARIANT", "IN", "OUT"}[v] }

type KTypeProjection struct {
	Variance *KVariance
	Type     *KType
}

var StarProjection = &KTypeProjection{}

func NewTypeProjection(variance *KVariance, t *KType) *KTypeProjection {
	if variance == nil && t != nil {
		panic(NewIllegalArgumentException(Ptr("Star projection must have no type specified."), nil))
	}
	if variance != nil && t == nil {
		panic(NewIllegalArgumentException(Ptr("The projection variance "+variance.String()+" requires type to be specified."), nil))
	}
	return &KTypeProjection{variance, t}
}
func ProjectType(variance KVariance, t *KType) *KTypeProjection {
	return NewTypeProjection(&variance, t)
}
func (p *KTypeProjection) String() string {
	if p.Type == nil {
		return "*"
	}
	return [...]string{"", "in ", "out "}[*p.Variance] + p.Type.String()
}
func (p *KTypeProjection) Equals(v any) bool {
	q, ok := v.(*KTypeProjection)
	if !ok || q == nil {
		return false
	}
	if p.Type == nil || q.Type == nil {
		return p.Type == q.Type
	}
	return *p.Variance == *q.Variance && p.Type.Equals(q.Type)
}
func (p *KTypeProjection) HashCode() int {
	if p.Type == nil {
		return 0
	}
	return HashCombine(int(*p.Variance), p.Type.HashCode())
}

type KTypeParameter struct {
	declaration string
	Name        string
	Bounds      []*KType
	Variance    KVariance
	Reified     bool
}

// ParameterToken builds a complete, local graph. No global lock or
// partially initialized cache entry is visible while linking recursive bounds.
func ParameterToken(declaration, name string, variance KVariance, reified bool, bounds func(*KTypeParameter) []*KType) *KTypeParameter {
	p := &KTypeParameter{declaration: declaration, Name: name, Variance: variance, Reified: reified}
	p.Bounds = bounds(p)
	return p
}
func (t *KTypeParameter) Equals(other any) bool {
	u, ok := other.(*KTypeParameter)
	return ok && u != nil && (t == u || t.declaration != "" && t.declaration == u.declaration)
}
func (t *KTypeParameter) HashCode() int { return HashString(t.declaration) }
func (t *KTypeParameter) String() string {
	switch t.Variance {
	case 1:
		return "in " + t.Name
	case 2:
		return "out " + t.Name
	}
	return t.Name
}

func (t *KTypeParameter) classifierName() string { return t.Name }

type KType struct {
	Classifier KClassifier
	Arguments  []*KTypeProjection
	Nullable   bool
}

func TypeToken(k KClassifier, nullable bool, args ...*KTypeProjection) *KType {
	if args == nil {
		args = []*KTypeProjection{}
	}
	return &KType{k, args, nullable}
}
func (t *KType) String() string {
	var str strings.Builder
	str.WriteString(t.Classifier.classifierName())
	if len(t.Arguments) != 0 {
		str.WriteByte('<')
		for i, arg := range t.Arguments {
			if i != 0 {
				str.WriteString(", ")
			}
			str.WriteString(arg.String())
		}
		str.WriteByte('>')
	}
	if t.Nullable {
		str.WriteByte('?')
	}
	return str.String()
}
func (t *KType) Equals(v any) bool {
	other, ok := v.(*KType)
	if !ok || other == nil || t.Nullable != other.Nullable || len(t.Arguments) != len(other.Arguments) || !Equals(t.Classifier, other.Classifier) {
		return false
	}
	for i, arg := range t.Arguments {
		if !arg.Equals(other.Arguments[i]) {
			return false
		}
	}
	return true
}
func (t *KType) HashCode() int { return HashString(t.String()) }
