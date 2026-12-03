package obs

import (
	"fmt"
	"os"
	"os/exec"
	"time"
)

type OBS struct {
	cmd  *exec.Cmd
	done chan struct{}
	err  error
}

func Launch() (*OBS, error) {
	candidate, err := Locate()
	if err != nil {
		return nil, fmt.Errorf("no obs")
	}
	cmd := exec.Command(candidate.Bin, append(candidate.Args, "--minimize-to-tray")...)

	if err := cmd.Start(); err != nil {
		return nil, fmt.Errorf("start obs: %w", err)
	}

	o := &OBS{cmd: cmd, done: make(chan struct{})}
	go func() {
		o.err = cmd.Wait()
		close(o.done)
	}()

	return o, nil
}

func (o *OBS) Done() <-chan struct{} { return o.done }

func (o *OBS) Stop(timeout time.Duration) error {
	if err := o.cmd.Process.Signal(os.Interrupt); err != nil {
		_ = o.cmd.Process.Kill()
	}

	select {
	case <-o.done:
	case <-time.After(timeout):
		_ = o.cmd.Process.Kill()
		<-o.done
	}
	return o.err
}
