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

type client struct {
	ip       string
	port     string
	password string

	ws *goobs.Client
}

type websocketConfig struct {
	ServerPort     int    `json:"server_port"`
	ServerPassword string `json:"server_password"`
}

// newWebsocketClient connects to an obs-websocket server (v5, default port 4455)
// and returns a client wrapping the authenticated connection.
func newWebsocketClient(ip, port, password string) (*client, error) {
	addr := net.JoinHostPort(ip, port)

	var opts []goobs.Option
	if password != "" {
		opts = append(opts, goobs.WithPassword(password))
	}

	ws, err := goobs.New(addr, opts...)
	if err != nil {
		return nil, fmt.Errorf("connect obs websocket %s: %w", addr, err)
	}

	return &client{
		ip:       ip,
		port:     port,
		password: password,
		ws:       ws,
	}, nil
}

func newWebsocketClientWithRetry(ip, port, password string, attempts int) (*client, error) {
	var err error
	var c *client
	sleepTime := time.Second * 1

	for i := range attempts {
		if c, err = newWebsocketClient(ip, port, password); err == nil {
			return c, nil
		}

		if i < attempts-1 {
			time.Sleep(sleepTime)
		}

		sleepTime *= 2
	}

	return nil, err
}

func getWebsocketConfig(obsConfigPath string) (websocketConfig, error) {
	path := filepath.Join(obsConfigPath, "plugin_config", "obs-websocket", "config.json")
	data, err := os.ReadFile(path)
	if err != nil {
		return websocketConfig{}, fmt.Errorf("read obs websocket config %s: %w", path, err)
	}

	var cfg websocketConfig
	if err := json.Unmarshal(data, &cfg); err != nil {
		return websocketConfig{}, fmt.Errorf("parse obs websocket config %s: %w", path, err)
	}

	return cfg, nil
}

func (c *client) close() error {
	if c.ws == nil {
		return nil
	}
	return c.ws.Disconnect()
}

func (c *client) startStream() error {
	if _, err := c.ws.Stream.StartStream(); err != nil {
		return fmt.Errorf("start stream: %w", err)
	}
	return nil
}

func (c *client) endStream() error {
	if _, err := c.ws.Stream.StopStream(); err != nil {
		return fmt.Errorf("stop stream: %w", err)
	}
	return nil
}
