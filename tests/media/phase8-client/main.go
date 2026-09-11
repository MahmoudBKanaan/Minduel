package main

import (
	"fmt"
	"os"
	"sync"
	"sync/atomic"
	"time"

	"github.com/livekit/media-sdk"
	"github.com/livekit/media-sdk/res"
	"github.com/livekit/media-sdk/res/testdata"
	"github.com/livekit/protocol/livekit"
	"github.com/livekit/protocol/logger"
	lksdk "github.com/livekit/server-sdk-go/v2"
	lkmedia "github.com/livekit/server-sdk-go/v2/pkg/media"
	"github.com/pion/webrtc/v4"
)

type countingWriter struct {
	samples atomic.Int64
}

func (w *countingWriter) WriteSample(media.PCM16Sample) error {
	count := w.samples.Add(1)
	if count%20 == 0 {
		fmt.Printf("E2EE_AUDIO_RECEIVED samples=%d\n", count)
	}
	return nil
}

func (w *countingWriter) Close() error { return nil }

func required(name string) string {
	value := os.Getenv(name)
	if value == "" {
		panic(name + " is required")
	}
	return value
}

func main() {
	url := required("LIVEKIT_URL")
	token := required("LIVEKIT_TOKEN")
	secret := required("E2EE_SHARED_SECRET")
	forceRelay := os.Getenv("FORCE_RELAY") == "true"
	muteAfter := time.Duration(0)
	if raw := os.Getenv("MUTE_AFTER_MILLIS"); raw != "" {
		var milliseconds int64
		if _, err := fmt.Sscan(raw, &milliseconds); err != nil || milliseconds < 1 {
			panic("MUTE_AFTER_MILLIS must be a positive integer")
		}
		muteAfter = time.Duration(milliseconds) * time.Millisecond
	}

	logger.InitFromConfig(&logger.Config{Level: "warn"}, "minduel-phase8")
	lksdk.SetLogger(logger.GetLogger())

	key, err := lksdk.DeriveKeyFromString(secret)
	if err != nil {
		panic(err)
	}

	roomReady := make(chan *lksdk.Room, 1)
	var subscribed atomic.Int64
	var remoteTracks sync.Map
	disconnected := make(chan struct{})
	callback := lksdk.NewRoomCallback()
	callback.OnDisconnectedWithReason = func(reason lksdk.DisconnectionReason) {
		fmt.Printf("CLIENT_REVOKED reason=%s\n", reason)
		select {
		case <-disconnected:
		default:
			close(disconnected)
		}
	}
	callback.OnTrackSubscribed = func(
		track *webrtc.TrackRemote,
		publication *lksdk.RemoteTrackPublication,
		_ *lksdk.RemoteParticipant,
	) {
		if track.Codec().MimeType != webrtc.MimeTypeOpus || publication.TrackInfo().GetEncryption() != livekit.Encryption_GCM {
			panic("received track is not GCM-encrypted Opus")
		}
		connectedRoom := <-roomReady
		roomReady <- connectedRoom
		decryptor, decryptError := lkmedia.NewGCMDecryptor(key, connectedRoom.SifTrailer())
		if decryptError != nil {
			panic(decryptError)
		}
		pcm, pcmError := lkmedia.NewPCMRemoteTrack(
			track,
			&countingWriter{},
			lkmedia.WithDecryptor(decryptor),
			lkmedia.WithTargetSampleRate(48_000),
			lkmedia.WithTargetChannels(1),
		)
		if pcmError != nil {
			panic(pcmError)
		}
		remoteTracks.Store(publication.SID(), pcm)
		fmt.Printf("E2EE_TRACK_SUBSCRIBED count=%d\n", subscribed.Add(1))
	}
	callback.OnTrackUnsubscribed = func(
		_ *webrtc.TrackRemote,
		publication *lksdk.RemoteTrackPublication,
		_ *lksdk.RemoteParticipant,
	) {
		if value, ok := remoteTracks.LoadAndDelete(publication.SID()); ok {
			value.(*lkmedia.PCMRemoteTrack).Close()
		}
	}

	options := []lksdk.ConnectOption{lksdk.WithAutoSubscribe(true), lksdk.WithConnectTimeout(30 * time.Second)}
	if forceRelay {
		options = append(options, lksdk.WithICETransportPolicy(webrtc.ICETransportPolicyRelay))
	}
	room, err := lksdk.ConnectToRoomWithToken(url, token, callback, options...)
	if err != nil {
		panic(err)
	}
	roomReady <- room
	defer room.Disconnect()
	fmt.Printf("CLIENT_CONNECTED ice_policy=%s\n", map[bool]string{true: "relay", false: "all"}[forceRelay])

	encryptor, err := lkmedia.NewGCMEncryptor(key, 0)
	if err != nil {
		panic(err)
	}
	track, err := lkmedia.NewPCMLocalTrack(
		lkmedia.DefaultOpusSampleRate,
		1,
		logger.GetLogger(),
		lkmedia.WithEncryptor(encryptor),
	)
	if err != nil {
		panic(err)
	}
	defer track.Close()
	publication, err := room.LocalParticipant.PublishTrack(track, &lksdk.TrackPublicationOptions{
		Name:       "minduel-synthetic-mono",
		Source:     livekit.TrackSource_MICROPHONE,
		Encryption: livekit.Encryption_GCM,
		Stereo:     false,
	})
	if err != nil {
		panic(err)
	}
	fmt.Println("E2EE_AUDIO_PUBLISHED codec=opus channels=1")

	go func() {
		samples := res.ReadOggAudioFile(testdata.TestAudioOgg, 48_000, 1)
		started := time.Now()
		for {
			for _, sample := range samples {
				if muteAfter > 0 && time.Since(started) >= muteAfter {
					publication.SetMuted(true)
					fmt.Printf("MICROPHONE_MUTED_IMMEDIATELY elapsed_ms=%d\n", time.Since(started).Milliseconds())
					return
				}
				if writeError := track.WriteSample(sample); writeError != nil {
					return
				}
				time.Sleep(15 * time.Millisecond)
			}
		}
	}()

	select {
	case <-disconnected:
	case <-time.After(90 * time.Second):
		panic("timed out waiting for authoritative disconnect")
	}
}
