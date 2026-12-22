module github.com/evil-kt/kgo

go 1.26.0

tool github.com/IceCream-QAQ/MixGo/cmd/mixgo

ignore (
	./build
	./docs
	./tests
	./toolchain/tests
)

require (
	github.com/IceCream-QAQ/MixGo v0.0.0-20261222052909-d4aa08535b6b
	golang.org/x/mod v0.43.0
	golang.org/x/tools v0.53.0
)

require golang.org/x/sync v0.25.0 // indirect
