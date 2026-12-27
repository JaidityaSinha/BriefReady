export function prepareReviewAudio(): AudioContext | null {
    if (!window.AudioContext) return null;
    try {
        const context = new window.AudioContext();
        void context.resume().catch((error: unknown) => {
            console.warn("Review sound could not be enabled.", error);
        });
        return context;
    } catch (error) {
        console.warn("Review sound is unavailable.", error);
        return null;
    }
}

export function playApprovalChime(context: AudioContext) {
    try {
        const now = context.currentTime;
        const notes = [
            { frequency: 660, startAt: now },
            { frequency: 880, startAt: now + 0.12 },
        ];

        notes.forEach(({ frequency, startAt }, index) => {
            const oscillator = context.createOscillator();
            const volume = context.createGain();
            oscillator.type = "sine";
            oscillator.frequency.setValueAtTime(frequency, startAt);
            volume.gain.setValueAtTime(0.0001, startAt);
            volume.gain.exponentialRampToValueAtTime(0.045, startAt + 0.015);
            volume.gain.exponentialRampToValueAtTime(0.0001, startAt + 0.16);
            oscillator.connect(volume);
            volume.connect(context.destination);
            oscillator.start(startAt);
            oscillator.stop(startAt + 0.17);
            if (index === notes.length - 1) {
                oscillator.addEventListener("ended", () => {
                    void context.close().catch((error: unknown) => {
                        console.warn("Review sound could not be closed.", error);
                    });
                }, { once: true });
            }
        });
    } catch (error) {
        console.warn("Approval sound could not be played.", error);
        void context.close().catch((closeError: unknown) => {
            console.warn("Review sound could not be closed.", closeError);
        });
    }
}

export function playRejectionCue(context: AudioContext) {
    try {
        const now = context.currentTime;
        const notes = [
            { frequency: 523, startAt: now },
            { frequency: 392, startAt: now + 0.14 },
        ];

        notes.forEach(({ frequency, startAt }, index) => {
            const oscillator = context.createOscillator();
            const volume = context.createGain();
            oscillator.type = "sine";
            oscillator.frequency.setValueAtTime(frequency, startAt);
            volume.gain.setValueAtTime(0.0001, startAt);
            volume.gain.exponentialRampToValueAtTime(0.032, startAt + 0.015);
            volume.gain.exponentialRampToValueAtTime(0.0001, startAt + 0.12);
            oscillator.connect(volume);
            volume.connect(context.destination);
            oscillator.start(startAt);
            oscillator.stop(startAt + 0.13);
            if (index === notes.length - 1) {
                oscillator.addEventListener("ended", () => {
                    void context.close().catch((error: unknown) => {
                        console.warn("Review sound could not be closed.", error);
                    });
                }, { once: true });
            }
        });
    } catch (error) {
        console.warn("Rejection sound could not be played.", error);
        void context.close().catch((closeError: unknown) => {
            console.warn("Review sound could not be closed.", closeError);
        });
    }
}

export function closeReviewAudio(context: AudioContext | null) {
    if (!context || context.state === "closed") return;
    void context.close().catch((error: unknown) => {
        console.warn("Review sound could not be closed.", error);
    });
}