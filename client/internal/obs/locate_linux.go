package obs

import (
	"os"
	"path/filepath"
)

const flatpakAppID = "com.obsproject.Studio"

func candidates() []launchCandidate {
	home, _ := os.UserHomeDir()
	return []launchCandidate{
		// Native package
		{
			bin:    "obs",
			config: filepath.Join(home, ".config/obs-studio"),
		},
		// Flatpak
		{
			bin:    filepath.Join("/var/lib/flatpak/exports/bin", flatpakAppID),
			config: filepath.Join(home, ".var/app/com.obsproject.Studio/config/obs-studio"),
		},
		{
			bin:    filepath.Join(home, ".local/share/flatpak/exports/bin", flatpakAppID),
			config: filepath.Join(home, ".var/app/com.obsproject.Studio/config/obs-studio"),
		},
		// Snap
		{
			bin:    "/snap/bin/obs-studio",
			config: filepath.Join(home, "snap/obs-studio/current/.config/obs-studio"),
		},
	}
}
