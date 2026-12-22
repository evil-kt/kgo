package kgoabi

import "math"

// Kotlin UInt has exactly 32 value bits even on 64-bit hosts.
func UAdd(a, b uint) uint       { return uint(uint32(a) + uint32(b)) }
func USub(a, b uint) uint       { return uint(uint32(a) - uint32(b)) }
func UMul(a, b uint) uint       { return uint(uint32(a) * uint32(b)) }
func UDiv(a, b uint) uint       { return uint(uint32(a) / uint32(b)) }
func URem(a, b uint) uint       { return uint(uint32(a) % uint32(b)) }
func UInc(a uint) uint          { return UAdd(a, 1) }
func UDec(a uint) uint          { return USub(a, 1) }
func UShl(a uint, n int) uint   { return uint(uint32(a) << (n & 31)) }
func UShr(a uint, n int) uint   { return uint(uint32(a) >> (n & 31)) }
func UAnd(a, b uint) uint       { return uint(uint32(a) & uint32(b)) }
func UOr(a, b uint) uint        { return uint(uint32(a) | uint32(b)) }
func UXor(a, b uint) uint       { return uint(uint32(a) ^ uint32(b)) }
func UInv(a uint) uint          { return uint(^uint32(a)) }
func IntToUInt(n int) uint      { return uint(uint32(n)) }
func LongToUInt(n int64) uint   { return uint(uint32(n)) }
func ULongToUInt(n uint64) uint { return uint(uint32(n)) }
func FloatToUInt(n float64) uint {
	if n >= math.MaxUint32 {
		return math.MaxUint32
	}
	if n <= 0 || math.IsNaN(n) {
		return 0
	}
	return uint(n)
}
func UIntToInt(n uint) int         { return int(int32(n)) }
func ULongToInt(n uint64) int      { return int(int32(n)) }
func LShl(a int64, n int) int64    { return a << (n & 63) }
func LShr(a int64, n int) int64    { return a >> (n & 63) }
func LUshr(a int64, n int) int64   { return int64(uint64(a) >> (n & 63)) }
func ULShl(a uint64, n int) uint64 { return a << (n & 63) }
func ULShr(a uint64, n int) uint64 { return a >> (n & 63) }
