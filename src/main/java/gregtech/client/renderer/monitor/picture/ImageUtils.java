package gregtech.client.renderer.monitor.picture;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

@SideOnly(Side.CLIENT)
final class ImageUtils {

    private ImageUtils() {}

    static boolean acceptsSize(int width, int height, int frames) {
        return width > 0 && height > 0 && width <= 16384 && height <= 16384 && frames <= 4096 &&
                (long) width * height * frames <= 32L * 1024 * 1024;
    }

    static ProcessedImageData decode(byte[] bytes) throws IOException {
        try (ImageInputStream stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IOException("Unknown monitor image format");
            ImageReader reader = readers.next();
            try {
                if ("gif".equalsIgnoreCase(reader.getFormatName())) {
                    GifDecoder decoder = new GifDecoder();
                    if (decoder.read(new ByteArrayInputStream(bytes)) != GifDecoder.STATUS_OK) {
                        throw new IOException("Invalid or oversized monitor GIF");
                    }
                    return new ProcessedImageData(decoder);
                }
                reader.setInput(stream, true, true);
                if (!acceptsSize(reader.getWidth(0), reader.getHeight(0), 1)) {
                    throw new IOException("Invalid or oversized monitor image");
                }
                return new ProcessedImageData(reader.read(0));
            } finally {
                reader.dispose();
            }
        }
    }
}
