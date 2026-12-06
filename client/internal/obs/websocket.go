package obs

import (
	"fmt"
	"net"

	"github.com/andreykaipov/goobs"
)

// NewWebsocketClient connects to an obs-websocket server (v5, default port 4455)
// and returns a Client wrapping the authenticated connection.
func NewWebsocketClient(ip, port, password string) (*Client, error) {
	addr := net.JoinHostPort(ip, port)

	var opts []goobs.Option
	if password != "" {
		opts = append(opts, goobs.WithPassword(password))
	}

	ws, err := goobs.New(addr, opts...)
	if err != nil {
		return nil, fmt.Errorf("connect obs websocket %s: %w", addr, err)
	}

	return &Client{
		ip:       ip,
		port:     port,
		password: password,
		ws:       ws,
	}, nil
}

func (c *Client) Close() error {
	if c.ws == nil {
		return nil
	}
	return c.ws.Disconnect()
}

func (c *Client) StartStream() error {
	if _, err := c.ws.Stream.StartStream(); err != nil {
		return fmt.Errorf("start stream: %w", err)
	}
	return nil
}

func (c *Client) EndStream() error {
	if _, err := c.ws.Stream.StopStream(); err != nil {
		return fmt.Errorf("stop stream: %w", err)
	}
	return nil
}
