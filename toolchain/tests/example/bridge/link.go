package bridge

import "demo.local/mixed/host"

func Forward(n int) int        { return host.Base(n) + 1 }
func TokenOf(n int) host.Token { return host.MakeToken(n) }
