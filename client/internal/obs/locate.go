package obs

import (
	"errors"
	"os/exec"
)

var ErrNotInstalled = errors.New("obs: not installed")

type launchCandidate struct {
	bin    string
	args   []string
	config string
}

func locate() (launchCandidate, error) {
	for _, c := range candidates() { // defined in the per-OS file
		if _, err := exec.LookPath(c.bin); err == nil {
			return c, nil
		}
	}
	return launchCandidate{}, ErrNotInstalled
}
