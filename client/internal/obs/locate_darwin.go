package obs

import (
	"os"
	"path/filepath"
)

func candidates() []LaunchCandidate {
	home, _ := os.UserHomeDir()
	return []LaunchCandidate{
		{
			Bin:    "/Applications/OBS.app/Contents/MacOS/OBS",
			Config: filepath.Join(home, "Library/Application Support/obs-studio"),
		},
		{
			Bin:    filepath.Join(home, "Applications/OBS.app/Contents/MacOS/OBS"),
			Config: filepath.Join(home, "Library/Application Support/obs-studio"),
		},
	}
}
