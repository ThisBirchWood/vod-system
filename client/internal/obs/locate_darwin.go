package obs

import (
	"os"
	"path/filepath"
)

func candidates() []launchCandidate {
	home, _ := os.UserHomeDir()
	return []launchCandidate{
		{
			bin:    "/Applications/OBS.app/Contents/MacOS/OBS",
			config: filepath.Join(home, "Library/Application Support/obs-studio"),
		},
		{
			bin:    filepath.Join(home, "Applications/OBS.app/Contents/MacOS/OBS"),
			config: filepath.Join(home, "Library/Application Support/obs-studio"),
		},
	}
}
