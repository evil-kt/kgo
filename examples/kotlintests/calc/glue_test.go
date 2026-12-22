package calc

import "testing"

func nextForTest(x int) int { return x + 1 }

func TestGoCallsKotlin(t *testing.T) {
	if answer := AnswerForGo(); answer != 42 {
		t.Fatalf("answer is %d", answer)
	}
}
