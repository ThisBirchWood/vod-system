package obs

import (
	"errors"
	"os/exec"
)

var ErrNotInstalled = errors.New("obs: not installed")

type LaunchCandidate struct {
	Bin    string
	Args   []string
	Config string
}

func Locate() (LaunchCandidate, error) {
	for _, c := range candidates() { // defined in the per-OS file
		if _, err := exec.LookPath(c.Bin); err == nil {
			return c, nil
		}
	}
	return LaunchCandidate{}, ErrNotInstalled
}
