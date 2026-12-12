package obs

import (
	"encoding/json"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"time"

	"github.com/andreykaipov/goobs"
)

type WebsocketConfig struct {
	ServerPort     int    `json:"server_port"`
	ServerPassword string `json:"server_password"`
}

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

func NewWebsocketClientWithRetry(ip, port, password string, attempts int) (*Client, error) {
	var err error
	var client *Client
	sleepTime := time.Second * 1

	for i := range attempts {
		if client, err = NewWebsocketClient(ip, port, password); err == nil {
			return client, err
		}
		fmt.Printf("obs: failed to connect to websocket, retrying in %f seconds...\n", sleepTime.Seconds())

		if i < attempts-1 {
			time.Sleep(sleepTime)
		}

		sleepTime *= 2
	}

	return nil, err
}

// Returns Port, Password and Error
func GetWebsocketConfig(obsConfigPath string) (WebsocketConfig, error) {
	path := filepath.Join(obsConfigPath, "plugin_config", "obs-websocket", "config.json")
	data, err := os.ReadFile(path)

	if err != nil {
		fmt.Println("read error:", err)
		return WebsocketConfig{}, err
	}

	var cfg WebsocketConfig
	if err := json.Unmarshal(data, &cfg); err != nil {
		return WebsocketConfig{}, err
	}

	return cfg, nil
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
