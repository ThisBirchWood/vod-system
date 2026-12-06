package main

import (
	"fmt"
	"os"
	"path/filepath"
	"time"

	"fyne.io/fyne/v2"
	"fyne.io/fyne/v2/app"
	"fyne.io/fyne/v2/widget"
	"github.com/gofrs/flock"

	"gitea.defaoite.dev/dylan/vod-system/client/internal/obs"
)

func main() {
	lockPath := filepath.Join(os.TempDir(), "vod-client.lock")
	fileLock := flock.New(lockPath)

	locked, err := fileLock.TryLock()
	if err != nil {
		_, _ = fmt.Fprintf(os.Stderr, "failed to acquire lock: %v\n", err)
		os.Exit(1)
	}

	if !locked {
		fmt.Println("vod-client is already running.")
		os.Exit(0)
	}

	defer func() {
		if err := fileLock.Unlock(); err != nil {
			_, _ = fmt.Fprintf(os.Stderr, "warning: failed to unlock %s: %v\n", lockPath, err)
		}
	}()

	obsInstance, err := obs.Launch()

	if err != nil {
		fmt.Println("no obs installation candidates")
		os.Exit(1)
	}

	defer func(obsInstance *obs.OBS, timeout time.Duration) {
		_ = obsInstance.Stop(timeout)
	}(obsInstance, 10*time.Second)

	// Open Window
	a := app.New()
	w := a.NewWindow("VoD Client")
	w.Resize(fyne.NewSize(400, 300))

	w.SetContent(widget.NewLabel("Hello, cross-platform VoD Client"))
	w.ShowAndRun()
}
