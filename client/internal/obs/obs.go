package obs

import (
	"errors"
	"fmt"
	"strconv"
	"time"
)

type Session struct {
	process *process
	client  *client
}

func Setup() (*Session, error) {
	// Launch OBS
	candidate, err := locate()
	if err != nil {
		return nil, fmt.Errorf("locate obs: %w", err)
	}

	obsInstance, err := launch(candidate)
	if err != nil {
		return nil, err
	}

	// Connect OBS Socket
	wsConfig, err := getWebsocketConfig(candidate.config)
	if err != nil {
		_ = obsInstance.stop(10 * time.Second)
		return nil, err
	}

	obsClient, err := newWebsocketClientWithRetry("localhost", strconv.Itoa(wsConfig.ServerPort), wsConfig.ServerPassword, 5)
	if err != nil {
		_ = obsInstance.stop(10 * time.Second)
		return nil, err
	}

	// Start Stream
	if err := obsClient.startStream(); err != nil {
		_ = obsInstance.stop(10 * time.Second)
		_ = obsClient.close()
		return nil, err
	}

	return &Session{
		process: obsInstance,
		client:  obsClient,
	}, nil
}

func (s *Session) Close() error {
	var errs []error

	if err := s.client.endStream(); err != nil {
		errs = append(errs, err)
	}

	if err := s.client.close(); err != nil {
		errs = append(errs, err)
	}

	if err := s.process.stop(10 * time.Second); err != nil {
		errs = append(errs, err)
	}

	return errors.Join(errs...)
}
