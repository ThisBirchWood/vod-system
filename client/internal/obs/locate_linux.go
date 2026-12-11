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
		{
			Bin:    "obs",
			Config: filepath.Join(home, ".config/obs-studio"),
		},
		// Flatpak
		{
			Bin:    filepath.Join("/var/lib/flatpak/exports/bin", flatpakAppID),
			Config: filepath.Join(home, ".var/app/com.obsproject.Studio/config/obs-studio"),
		},
		{
			Bin:    filepath.Join(home, ".local/share/flatpak/exports/bin", flatpakAppID),
			Config: filepath.Join(home, ".var/app/com.obsproject.Studio/config/obs-studio"),
		},
		// Snap
		{
			Bin:    "/snap/bin/obs-studio",
			Config: filepath.Join(home, "snap/obs-studio/current/.config/obs-studio"),
		},
	}
}
