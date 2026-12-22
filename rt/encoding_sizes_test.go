package rt

import (
	"math"
	"testing"
)

func TestHexSizesAndGroups(t *testing.T) {
	for line := 1; line <= 15; line++ {
		for group := 1; group <= 15; group++ {
			h := NewHexFormat(false)
			b := h.Bytes
			b.BytesPerLine = line
			b.BytesPerGroup = group
			b.GroupSeparator = "--"
			b.ByteSeparator = " "
			b.BytePrefix = "x"
			b.ByteSuffix = "h"
			for n := range 65 {
				text := FormatHexBytes(make([]int8, n), 0, n, h)
				if size := b.sizing(); uint64(len(text)) != size.size(n) || size.maxBytes(len(text)) != n {
					t.Fatalf("bytes %d, line %d group %d", n, line, group)
				}
			}
		}
	}
	const limit = math.MaxInt32
	if n := HexParsedSize(limit, limit, limit, limit, limit, limit, limit); n != 1 {
		t.Fatalf("huge options: %d", n)
	}
}
func TestCodecSizes(t *testing.T) {
	for _, encoding := range []*Base64{Base64Default, Base64UrlSafe, Base64Mime, Base64Pem} {
		for option := PaddingOptionPresent; option <= PaddingOptionAbsentOptional; option++ {
			codec := encoding.WithPadding(option)
			for n := range 240 {
				bytes := make([]int8, n)
				data := codec.EncodeBytes(bytes, 0, n)
				if codec.EncodeSize(n) != len(data) || codec.DecodeSize(data, 0, len(data)) != n {
					t.Fatalf("width=%d padding=%v n=%d", encoding.width, option, n)
				}
			}
		}
	}
}
