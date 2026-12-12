package obs

import (
	"fmt"
	"os"
	"os/exec"
	"strconv"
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

type Session struct {
	process *Process
	client  *Client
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

func Setup() (*Session, error) {
	// Launch OBS
	candidate, err := Locate()
	if err != nil {
		fmt.Fprint(os.Stderr, "obs: could not find installation candidate")
		return nil, err
	}

	obsInstance, err := Launch(candidate)

	if err != nil {
		_, _ = fmt.Fprintf(os.Stderr, "no obs installation candidates\n")
		return nil, err
	}

	// Connect OBS Socket
	websocketConfig, err := GetWebsocketConfig(candidate.Config)
	obsClient, err := NewWebsocketClientWithRetry("localhost", strconv.Itoa(websocketConfig.ServerPort), websocketConfig.ServerPassword, 5)
	if err != nil {
		_ = obsInstance.Stop(time.Second * 10)
		_, _ = fmt.Fprintf(os.Stderr, "obs: failed to connect websocket\n")
		return nil, err
	}

	// Start Stream
	err = obsClient.StartStream()
	if err != nil {
		_ = obsInstance.Stop(time.Second * 10)
		_ = obsClient.Close()
		return nil, err
	}

	return &Session{
		process: obsInstance,
		client:  obsClient,
	}, nil
}

func (s *Session) Close() error {
	err := s.client.Close()
	if err != nil {
		return err
	}

	err = s.process.Stop(10 * time.Second)
	if err != nil {
		return err
	}

	return nil
}
