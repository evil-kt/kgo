package rt

import (
	"context"
	"math"
	"strconv"
	"strings"
)

type SharingCommand int

const (
	SharingCommandStart SharingCommand = iota
	SharingCommandStop
	SharingCommandStopAndResetReplayCache
)

func (c SharingCommand) String() string {
	return [...]string{"START", "STOP", "STOP_AND_RESET_REPLAY_CACHE"}[c]
}

// Eager and lazy sharing have dedicated start paths. Timed policies and
// custom policies use the same command flow consumed by the sharing job.
type SharingPolicy struct {
	Mode                          int
	StopTimeout, ReplayExpiration int64
	commands                      func(*HotFlow[int]) Flow[SharingCommand]
}

var SharingEagerly = &SharingPolicy{Mode: 0, ReplayExpiration: math.MaxInt64}
var SharingLazily = &SharingPolicy{Mode: 1, ReplayExpiration: math.MaxInt64}

func SharingWhileSubscribed(stop, expire int64) *SharingPolicy {
	if stop < 0 || expire < 0 {
		panic(NewIllegalArgumentException(Ptr("Sharing timeouts cannot be negative"), nil))
	}
	return &SharingPolicy{Mode: 2, StopTimeout: stop, ReplayExpiration: expire}
}
func SharingWhileWithCommands[F FlowRef[SharingCommand]](stop, expire int64, commands func(*HotFlow[int]) F) *SharingPolicy {
	policy := SharingWhileSubscribed(stop, expire)
	policy.commands = func(count *HotFlow[int]) Flow[SharingCommand] { return commands(count).KgoFlow() }
	return policy
}
func CustomSharingPolicy[F FlowRef[SharingCommand]](commands func(*HotFlow[int]) F) *SharingPolicy {
	return &SharingPolicy{Mode: 3, commands: func(count *HotFlow[int]) Flow[SharingCommand] { return commands(count).KgoFlow() }}
}
func (p *SharingPolicy) Command(count *HotFlow[int]) Flow[SharingCommand] {
	if p.commands != nil {
		return p.commands(count)
	}
	if p.Mode == 0 {
		return NewFlow(func(ctx context.Context, emit func(context.Context, SharingCommand)) { emit(ctx, SharingCommandStart) })
	}
	if p.Mode != 1 {
		panic(NewIllegalStateException(Ptr("Missing sharing command factory"), nil))
	}
	return func(ctx context.Context, emit func(context.Context, SharingCommand)) {
		started := false
		count.AsFlow()(ctx, func(c context.Context, active int) {
			if !started && active > 0 {
				started = true
				emit(c, SharingCommandStart)
			}
		})
	}
}
func (p *SharingPolicy) String() string {
	switch p.Mode {
	case 0:
		return "SharingStarted.Eagerly"
	case 1:
		return "SharingStarted.Lazily"
	case 2:
		var parts []string
		if p.StopTimeout > 0 {
			parts = append(parts, "stopTimeout="+strconv.FormatInt(p.StopTimeout, 10)+"ms")
		}
		if p.ReplayExpiration < math.MaxInt64 {
			parts = append(parts, "replayExpiration="+strconv.FormatInt(p.ReplayExpiration, 10)+"ms")
		}
		return "SharingStarted.WhileSubscribed(" + strings.Join(parts, ", ") + ")"
	}
	return IdentityText(p)
}
func (p *SharingPolicy) Equals(other any) bool {
	q, ok := other.(*SharingPolicy)
	return ok && (p == q || p != nil && q != nil && p.Mode == 2 && q.Mode == 2 &&
		p.StopTimeout == q.StopTimeout && p.ReplayExpiration == q.ReplayExpiration)
}
func (p *SharingPolicy) HashCode() int {
	if p.Mode == 2 {
		return HashCombine(HashLong(p.StopTimeout), HashLong(p.ReplayExpiration))
	}
	return IdentityHash(p)
}
