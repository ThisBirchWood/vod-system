package obs

import (
	"fmt"
	"os/exec"
)

func Launch() (*Process, error) {
	candidate, err := Locate()
	if err != nil {
		return nil, fmt.Errorf("no obs")
	}
	cmd := exec.Command(candidate.Bin, append(candidate.Args, "--minimize-to-tray")...)

	if err := cmd.Start(); err != nil {
		return nil, fmt.Errorf("start obs: %w", err)
	}

	o := &Process{cmd: cmd, done: make(chan struct{})}
	go func() {
		o.err = cmd.Wait()
		close(o.done)
	}()

	return o, nil
}
