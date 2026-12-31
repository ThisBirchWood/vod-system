 // App.jsx
import { BrowserRouter as Router, Routes, Route } from 'react-router-dom';
import MainLayout from './layouts/MainLayout';
import ClipUpload from './pages/ClipUpload';
import ClipEdit from './pages/ClipEdit';
import Home from './pages/Home';
import {useEffect} from "react";
import MyClips from './pages/MyClips';
import MyVods from './pages/MyVods';
import RecycleBin from './pages/RecycleBin';
import MediaPlayer from "./pages/MediaPlayer.tsx";
import { getVodById, getVodMediaUrl, patchVod } from "./utils/api/vods.ts";
import { getClipById, getClipMediaUrl, patchClip } from "./utils/api/clips.ts";
import EditClip from "./pages/EditClip.tsx";
import EditVod from "./pages/EditVod.tsx";
import Profile from "./pages/Profile.tsx";
import StreamControl from "./pages/StreamControl.tsx";
import StreamHistory from "./pages/StreamHistory.tsx";
import { GoogleOAuthProvider } from '@react-oauth/google';
import {config} from "./config.ts";
 import NotFound from "./pages/NotFound.tsx";
import AuthProvider from "./auth/AuthProvider.tsx";
import ThemeProvider from "./theme/ThemeProvider.tsx";
 import RequireAuth from "./auth/RequireAuth.tsx";


function App() {
    useEffect(() => {
        document.title = "VoD System";
    }, []);

    return (
        <GoogleOAuthProvider clientId={config.googleClientId}>
            <ThemeProvider>
                <AuthProvider>
                    <Router>
                            <Routes>
                            <Route element={<MainLayout />}>
                                <Route path="/" element={<Home />} />
                                <Route path="/create" element={<ClipUpload />} />
                                <Route path="/create/:id" element={<ClipEdit />} />

                                <Route path="/video/:id" element={<MediaPlayer noun="Clip" getMediaUrl={getClipMediaUrl} fetchDetails={getClipById} update={patchClip} />} />
                                <Route path="/vod/:id" element={<MediaPlayer noun="VoD" getMediaUrl={getVodMediaUrl} fetchDetails={getVodById} update={patchVod} />} />

                                <Route element={<RequireAuth />}>
                                    <Route path="/my-clips" element={<MyClips />} />
                                    <Route path="/my-vods" element={<MyVods />} />
                                    <Route path="/recycle-bin" element={<RecycleBin />} />
                                    <Route path="/clips/:id/edit" element={<EditClip />} />
                                    <Route path="/vods/:id/edit" element={<EditVod />} />
                                    <Route path="/profile" element={<Profile />} />
                                    <Route path="/stream" element={<StreamControl />} />
                                    <Route path="/stream/history" element={<StreamHistory />} />
                                </Route>

                                <Route path="*" element={<NotFound />} />
                            </Route>
                        </Routes>
                    </Router>
                </AuthProvider>
            </ThemeProvider>
        </ GoogleOAuthProvider>
    );
}

export default App;