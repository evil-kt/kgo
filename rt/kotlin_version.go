package rt

import (
	"fmt"
	"sync"
)

// The active frontend supplies the language library version, independently
// of the Go SDK and of the MixGo host version.
type KotlinVersion struct{ Major, Minor, Patch int }

func NewKotlinVersion(major, minor, patch int) *KotlinVersion {
	v := &KotlinVersion{major, minor, patch}
	if uint(major) > 255 || uint(minor) > 255 || uint(patch) > 255 {
		panic(NewIllegalArgumentException(Ptr("Version components are out of range: "+v.String()), nil))
	}
	return v
}

var libraryVersions sync.Map

func CurrentKotlinVersion(major, minor, patch int) *KotlinVersion {
	v := NewKotlinVersion(major, minor, patch)
	current, _ := libraryVersions.LoadOrStore(*v, v)
	return current.(*KotlinVersion)
}
func (v *KotlinVersion) String() string                     { return fmt.Sprintf("%d.%d.%d", v.Major, v.Minor, v.Patch) }
func (v *KotlinVersion) HashCode() int                      { return (v.Major << 16) | (v.Minor << 8) | v.Patch }
func (v *KotlinVersion) CompareTo(other *KotlinVersion) int { return v.HashCode() - other.HashCode() }
func (v *KotlinVersion) Equals(other any) bool {
	o, ok := other.(*KotlinVersion)
	return ok && o != nil && *v == *o
}
func (v *KotlinVersion) AtLeast(major, minor, patch int) bool {
	return v.Major > major || v.Major == major && (v.Minor > minor || v.Minor == minor && v.Patch >= patch)
}
