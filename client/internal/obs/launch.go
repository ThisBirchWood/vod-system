package obs

import (
	"fmt"
	"os"
	"os/exec"
	"time"
)

type process struct {
	cmd  *exec.Cmd
	done chan struct{}
	err  error
}

func launch(candidate launchCandidate) (*process, error) {
	cmd := exec.Command(candidate.bin, append(candidate.args, "--minimize-to-tray", "--disable-shutdown-check")...)

	if err := cmd.Start(); err != nil {
		return nil, fmt.Errorf("start obs: %w", err)
	}

	p := &process{cmd: cmd, done: make(chan struct{})}
	go func() {
		p.err = cmd.Wait()
		close(p.done)
	}()

	return p, nil
}

func (p *process) stop(timeout time.Duration) error {
	if err := p.cmd.Process.Signal(os.Interrupt); err != nil {
		_ = p.cmd.Process.Kill()
	}

	select {
	case <-p.done:
	case <-time.After(timeout):
		_ = p.cmd.Process.Kill()
		<-p.done
	}
	return p.err
}
