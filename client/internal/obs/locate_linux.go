package obs

import (
	"os"
	"path/filepath"
)

const flatpakAppID = "com.obsproject.Studio"

func candidates() []LaunchCandidate {
	home, _ := os.UserHomeDir()
	return []LaunchCandidate{
		// Native package
		{Bin: "obs"},
		// Flatpak
		{Bin: filepath.Join("/var/lib/flatpak/exports/bin", flatpakAppID)},
		{Bin: filepath.Join(home, ".local/share/flatpak/exports/bin", flatpakAppID)},
		// Snap
		{Bin: "/snap/bin/obs-studio"},
	}
}
