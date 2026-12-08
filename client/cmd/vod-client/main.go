package main

import (
	"fmt"
	"os"
	"path/filepath"

	"fyne.io/fyne/v2"
	"fyne.io/fyne/v2/app"
	"fyne.io/fyne/v2/widget"
	"gitea.defaoite.dev/dylan/vod-system/client/internal/obs"
	"github.com/gofrs/flock"
)

func main() {
	lockPath := filepath.Join(os.TempDir(), "vod-client.lock")
	fileLock := flock.New(lockPath)

	locked, err := fileLock.TryLock()
	if err != nil {
		_, _ = fmt.Fprintf(os.Stderr, "error: failed to acquire lock: %v\n", err)
		os.Exit(1)
	}

	if !locked {
		_, _ = fmt.Fprintf(os.Stderr, "error: vod-client is already running\n")
		return
	}

	defer func() {
		if err := fileLock.Unlock(); err != nil {
			_, _ = fmt.Fprintf(os.Stderr, "warning: failed to unlock %s: %v\n", lockPath, err)
		}
	}()

	session, err := obs.Setup()

	if err != nil {
		_, _ = fmt.Fprintf(os.Stderr, "error: obs failed to start: %v\n", err)
		return
	}

	defer func(oSession *obs.Session) {
		_ = oSession.Close()
	}(session)

	// Open Window
	a := app.New()
	w := a.NewWindow("VoD Client")
	w.Resize(fyne.NewSize(400, 300))

	w.SetContent(widget.NewLabel("Hello, cross-platform VoD Client"))
	w.ShowAndRun()
}
