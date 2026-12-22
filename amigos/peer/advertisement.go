package peer

import (
	"encoding/json"
	"fmt"
	"regexp"
	"strconv"
)

// A capability is an offer. Callers supply their own supported versions.
type Capability struct {
	Name, Channel string
	Major, Minor  uint64
}

// A nil slice denotes a missing field. An empty, non-nil slice is an
// explicit empty set. A suffix is a discovery hint, never exclusive ownership.
type Advertisement struct {
	Extensions   []string
	Capabilities []Capability
}

var (
	extensionPattern  = regexp.MustCompile(`^[a-z0-9][a-z0-9_+-]*$`)
	capabilityPattern = regexp.MustCompile(`^([a-z][a-z0-9._-]*):([a-z][a-z0-9_-]*):(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$`)
)

func ParseCapability(s string) (Capability, error) {
	m := capabilityPattern.FindStringSubmatch(s)
	if m == nil {
		return Capability{}, fmt.Errorf("invalid capability %q", s)
	}
	major, e1 := strconv.ParseUint(m[3], 10, 64)
	minor, e2 := strconv.ParseUint(m[4], 10, 64)
	if e1 != nil || e2 != nil {
		return Capability{}, fmt.Errorf("out-of-range version in %q", s)
	}
	return Capability{m[1], m[2], major, minor}, nil
}

func stringSet(key string, raw json.RawMessage) ([]string, error) {
	if raw == nil {
		return nil, nil
	}
	var items []string
	if err := json.Unmarshal(raw, &items); err != nil || items == nil {
		return nil, fmt.Errorf("metadata.%s must be an array of strings", key)
	}
	seen := make(map[string]bool, len(items))
	for _, s := range items {
		if seen[s] {
			return nil, fmt.Errorf("duplicate metadata.%s entry %q", key, s)
		}
		seen[s] = true
	}
	return items, nil
}

// ParseAdvertisement is for AmiGos and manifest checks. The host continues
// to pass through arbitrary metadata without interpreting any of these keys.
func ParseAdvertisement(raw json.RawMessage) (Advertisement, error) {
	var obj map[string]json.RawMessage
	if len(raw) > 0 {
		if err := json.Unmarshal(raw, &obj); err != nil {
			return Advertisement{}, err
		}
	}
	return parseFields(obj)
}

func parseFields(obj map[string]json.RawMessage) (Advertisement, error) {
	var a Advertisement
	exts, err := stringSet("extensions", obj["extensions"])
	if err != nil {
		return a, err
	}
	for _, ext := range exts {
		if !extensionPattern.MatchString(ext) {
			return a, fmt.Errorf("invalid extension %q", ext)
		}
	}
	a.Extensions = exts
	tags, err := stringSet("capabilities", obj["capabilities"])
	if err != nil {
		return a, err
	}
	if tags != nil {
		a.Capabilities = make([]Capability, 0, len(tags))
		for _, tag := range tags {
			c, err := ParseCapability(tag)
			if err != nil {
				return Advertisement{}, err
			}
			a.Capabilities = append(a.Capabilities, c)
		}
	}
	return a, nil
}

// Select picks the highest exact intersection in a single channel.
// In particular 1.10 sorts above 1.9 and neither implies support for 1.0.
func (a Advertisement) Select(name, channel string, client []Capability) (Capability, bool) {
	var best Capability
	found := false
	supported := make(map[Capability]bool, len(client))
	for _, c := range client {
		supported[c] = true
	}
	for _, c := range a.Capabilities {
		if c.Name != name || c.Channel != channel || !supported[c] {
			continue
		}
		if !found || c.Major > best.Major || (c.Major == best.Major && c.Minor > best.Minor) {
			best, found = c, true
		}
	}
	return best, found
}

// Existing stdio endpoints use integers. Translate only stable N.0.
// Legacy versions are either the sole source or a checked compatibility copy.
func (a Advertisement) serviceVersion(name string, legacy, supported []int) (int, error) {
	if a.Capabilities == nil {
		for _, v := range legacy {
			if v > 0 {
				a.Capabilities = append(a.Capabilities, Capability{name, "stable", uint64(v), 0})
			}
		}
	} else if legacy != nil {
		expected := make(map[uint64]bool)
		for _, c := range a.Capabilities {
			if c.Name == name && c.Channel == "stable" && c.Minor == 0 {
				expected[c.Major] = true
			}
		}
		for _, v := range legacy {
			if v <= 0 || !expected[uint64(v)] {
				return 0, fmt.Errorf("conflicting service versions")
			}
			delete(expected, uint64(v))
		}
		if len(expected) != 0 {
			return 0, fmt.Errorf("conflicting service versions")
		}
	}
	var client []Capability
	for _, v := range supported {
		if v > 0 {
			client = append(client, Capability{name, "stable", uint64(v), 0})
		}
	}
	best, ok := a.Select(name, "stable", client)
	if !ok {
		return 0, fmt.Errorf("no common service version")
	}
	return int(best.Major), nil
}
