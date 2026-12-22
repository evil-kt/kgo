module demo.local/app

go 1.26.0

require demo.local/scores v1.0.0

replace demo.local/scores => ../scores
