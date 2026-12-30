package javax.sound.sampled;

import java.util.Collections;
import java.util.Map;

/**
 * Lightweight Android runtime shim for Jump3r's pure-Java LAME MP3 encoder,
 * which references javax.sound.sampled.AudioFormat without using desktop audio I/O.
 */
public class AudioFormat {
    protected Encoding encoding;
    protected float sampleRate;
    protected int sampleSizeInBits;
    protected int channels;
    protected int frameSize;
    protected float frameRate;
    protected boolean bigEndian;
    private Map<String, Object> properties;

    public AudioFormat(
        float sampleRate,
        int sampleSizeInBits,
        int channels,
        boolean signed,
        boolean bigEndian
    ) {
        this(
            signed ? Encoding.PCM_SIGNED : Encoding.PCM_UNSIGNED,
            sampleRate,
            sampleSizeInBits,
            channels,
            (channels == -1 || sampleSizeInBits == -1) ? -1 : ((sampleSizeInBits + 7) / 8) * channels,
            sampleRate,
            bigEndian
        );
    }

    public AudioFormat(
        Encoding encoding,
        float sampleRate,
        int sampleSizeInBits,
        int channels,
        int frameSize,
        float frameRate,
        boolean bigEndian
    ) {
        this.encoding = encoding;
        this.sampleRate = sampleRate;
        this.sampleSizeInBits = sampleSizeInBits;
        this.channels = channels;
        this.frameSize = frameSize;
        this.frameRate = frameRate;
        this.bigEndian = bigEndian;
        this.properties = Collections.emptyMap();
    }

    public Encoding getEncoding() { return encoding; }
    public float getSampleRate() { return sampleRate; }
    public int getSampleSizeInBits() { return sampleSizeInBits; }
    public int getChannels() { return channels; }
    public int getFrameSize() { return frameSize; }
    public float getFrameRate() { return frameRate; }
    public boolean isBigEndian() { return bigEndian; }
    public Map<String, Object> properties() { return properties; }
    public Object getProperty(String key) { return properties.get(key); }

    public static class Encoding {
        public static final Encoding PCM_SIGNED = new Encoding("PCM_SIGNED");
        public static final Encoding PCM_UNSIGNED = new Encoding("PCM_UNSIGNED");
        public static final Encoding PCM_FLOAT = new Encoding("PCM_FLOAT");
        public static final Encoding ULAW = new Encoding("ULAW");
        public static final Encoding ALAW = new Encoding("ALAW");

        private final String name;

        public Encoding(String name) {
            this.name = name;
        }

        @Override
        public final boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Encoding)) return false;
            Encoding other = (Encoding) obj;
            return name != null && name.equals(other.name);
        }

        @Override
        public final int hashCode() {
            return name == null ? 0 : name.hashCode();
        }

        @Override
        public final String toString() {
            return name;
        }
    }
}
