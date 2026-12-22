package rt

import (
	"bytes"
	"crypto/rand"
	"encoding/binary"
	"encoding/hex"
	"fmt"
	"github.com/evil-kt/kgo/rt/internal/text16"
	"strings"
	"sync"
	"time"
)

type Uuid [16]byte
type UuidCompanion struct{ marker byte }

var UuidFactory = new(UuidCompanion)

func canonicalUUID(u Uuid) *Uuid {
	if u == (Uuid{}) {
		return NilUuid
	}
	return &u
}

var NilUuid = new(Uuid)
var UuidOrder Comparator[*Uuid] = ComparatorFunc[*Uuid](func(a, b *Uuid) int { return a.CompareTo(b) })

func UUIDFromUnsigned(hi, lo uint64) *Uuid {
	var out Uuid
	binary.BigEndian.PutUint64(out[:8], hi)
	binary.BigEndian.PutUint64(out[8:], lo)
	return canonicalUUID(out)
}
func UUIDFromLongs(hi, lo int64) *Uuid { return UUIDFromUnsigned(uint64(hi), uint64(lo)) }
func uuidByteCount[T int8 | uint8](a []T) {
	if len(a) == 16 {
		return
	}
	var text strings.Builder
	for i, v := range a[:min(32, len(a))] {
		if i > 0 {
			text.WriteString(", ")
		}
		fmt.Fprint(&text, v)
	}
	if len(a) > 32 {
		text.WriteString(", ...")
	}
	msg := fmt.Sprintf("Expected 16 bytes for a UUID, but was [%s] of size %d", text.String(), len(a))
	panic(NewIllegalArgumentException(&msg, nil))
}
func UUIDFromBytes(a []byte) *Uuid {
	uuidByteCount(a)
	return canonicalUUID(Uuid(a))
}
func UUIDFromSignedBytes(a []int8) *Uuid {
	uuidByteCount(a)
	return canonicalUUID(Uuid(Bytes(a)))
}
func (u *Uuid) High() uint64      { return binary.BigEndian.Uint64(u[:8]) }
func (u *Uuid) Low() uint64       { return binary.BigEndian.Uint64(u[8:]) }
func (u *Uuid) ByteArray() []byte { return bytes.Clone(u[:]) }
func (u *Uuid) String() string {
	raw := u.Hex()
	return raw[:8] + "-" + raw[8:12] + "-" + raw[12:16] + "-" + raw[16:20] + "-" + raw[20:]
}
func (u *Uuid) Hex() string               { return hex.EncodeToString(u[:]) }
func (u *Uuid) Equals(other any) bool     { o, ok := other.(*Uuid); return ok && o != nil && *o == *u }
func (u *Uuid) CompareTo(other *Uuid) int { return bytes.Compare(u[:], other[:]) }
func (u *Uuid) HashCode() int             { return HashLong(int64(u.High() ^ u.Low())) }
func ParseUUID(text string, form int, strict bool) *Uuid {
	s := text
	if form != 32 && len(s) == 36 && s[8] == '-' && s[13] == '-' && s[18] == '-' && s[23] == '-' {
		s = strings.ReplaceAll(s, "-", "")
	} else if form == 36 || len(s) != 32 {
		s = ""
	}
	if len(s) == 32 {
		var u Uuid
		if _, err := hex.Decode(u[:], []byte(s)); err == nil {
			return canonicalUUID(u)
		}
	}
	if strict {
		chars := text16.Units(text)
		if len(chars) == 36 && form != 32 {
			for _, pos := range []int{8, 13, 18, 23} {
				if chars[pos] != '-' {
					message := fmt.Sprintf("Expected '-' (hyphen) at index %d, but was '%s'", pos, text16.Char(chars[pos]))
					panic(NewIllegalArgumentException(&message, nil))
				}
			}
		}
		head := text16.Text(chars[:min(64, len(chars))])
		if len(chars) > 64 {
			head += "..."
		}
		reason := fmt.Sprintf("Expected a UUID, but was \"%s\" of length %d", head, len(chars))
		panic(NewIllegalArgumentException(&reason, nil))
	}
	return nil
}
func UUIDv4() *Uuid {
	var value Uuid
	rand.Read(value[:])
	value[6] = 0x40 | value[6]&0x0f
	value[8] = 0x80 | value[8]&0x3f
	return &value
}
func UUIDv7At(milliseconds int64) *Uuid {
	var value Uuid
	rand.Read(value[6:])
	for i := 0; i < 6; i++ {
		value[5-i] = byte(milliseconds >> (i * 8))
	}
	value[6] = 0x70 | value[6]&0x0f
	value[8] = 0x80 | value[8]&0x3f
	return &value
}

// Increment the 12-bit rand_a field within one millisecond. A new
// timestamp starts in the lower quarter of its range, leaving headroom
// for bursts. Keep fresh random bits in rand_b even on a backward clock.
type uuidSequence struct {
	mu          sync.Mutex
	started     bool
	millisecond int64
	counter     uint16
}

var uuidClock uuidSequence

func (seq *uuidSequence) next(ms int64) *Uuid {
	value := UUIDv7At(ms)
	seq.mu.Lock()
	defer seq.mu.Unlock()
	if !seq.started || ms > seq.millisecond || seq.counter == 0x0fff {
		if seq.started && ms <= seq.millisecond {
			ms = seq.millisecond + 1
		}
		seq.started = true
		seq.millisecond = ms
		seq.counter = binary.BigEndian.Uint16(value[6:8]) & 0x03ff
	} else {
		seq.counter++
	}
	word := uint64(seq.millisecond)<<16 | 0x7000 | uint64(seq.counter)
	binary.BigEndian.PutUint64(value[:8], word)
	return value
}
func UUIDv7() *Uuid { return uuidClock.next(time.Now().UnixMilli()) }
func UUIDv7WithClock(clock KotlinClock) *Uuid {
	// Read user code outside the generator's critical section.
	return uuidClock.next(clock.Now().Millis())
}
