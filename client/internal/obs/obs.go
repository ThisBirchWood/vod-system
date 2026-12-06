package obs

import (
	"fmt"
	"os"
	"os/exec"
	"time"

	"github.com/andreykaipov/goobs"
)

type Process struct {
	cmd  *exec.Cmd
	done chan struct{}
	err  error
}

type Client struct {
	ip       string
	port     string
	password string

	ws *goobs.Client
}

func (o *Process) Done() <-chan struct{} { return o.done }

func (o *Process) Stop(timeout time.Duration) error {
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

func Setup() error {
	obsInstance, err := Launch()

	if err != nil {
		_, _ = fmt.Fprintf(os.Stderr, "no obs installation candidates\n")
		return err
	}

	defer func(obsInstance *Process, timeout time.Duration) {
		_ = obsInstance.Stop(timeout)
	}(obsInstance, 10*time.Second)

	obsClient, err := NewWebsocketClient("localhost", "4455", "6BQWrpHLbyJxNLPJ")
	if err != nil {
		_, _ = fmt.Fprintf(os.Stderr, "obs: failed to connect websocket\n")
		return err
	}

	defer func(client *Client) {
		_ = client.Close()
	}(obsClient)

	err = obsClient.StartStream()
	if err != nil {
		return err
	}

	return nil
}
