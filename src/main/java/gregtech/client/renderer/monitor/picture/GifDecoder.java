package gregtech.client.renderer.monitor.picture;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;

/**
 * No copyright asserted on the source code of this class. May be used for
 * any purpose, however, refer to the Unisys LZW patent for any additional
 * restrictions. Please forward any corrections to questions at fmsware.com.
 *
 * @author Kevin Weiner, FM Software; LZW decoder adapted from John Cristy's ImageMagick.
 * @version 1.03 November 2003
 */
@SideOnly(Side.CLIENT)
final class GifDecoder {
    public static final int STATUS_OK = 0;

    public static final int STATUS_FORMAT_ERROR = 1;

    private BufferedInputStream in;
    private int status;

    private int width;
    private int height;
    private boolean gctFlag;
    private int gctSize;

    private int[] gct;
    private int[] lct;
    private int[] act;

    private int bgIndex;
    private int bgColor;
    private int lastBgColor;

    private boolean lctFlag;
    private boolean interlace;
    private int lctSize;

    private int ix, iy, iw, ih;
    private Rectangle lastRect;
    private BufferedImage image;
    private BufferedImage lastImage;

    private byte[] block = new byte[256];
    private int blockSize = 0;

    private int dispose = 0;

    private int lastDispose = 0;
    private boolean transparency = false;
    private int delay = 0;
    private int transIndex;

    private static final int MaxStackSize = 4096;

    private short[] prefix;
    private byte[] suffix;
    private byte[] pixelStack;
    private byte[] pixels;

    private ArrayList<GifFrame> frames;
    private int frameCount;

    static class GifFrame {
        public GifFrame(BufferedImage im, int del) {
            image = im;
            delay = del;
        }

        public BufferedImage image;
        public int delay;
    }

    int getDelay(int n) {
        return frames.get(n).delay;
    }

    public int getFrameCount() {
        return frameCount;
    }

    private void setPixels() {
        int[] dest = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();

        if (lastDispose > 0) {
            if (lastDispose == 3) {
                int n = frameCount - 2;
                if (n > 0) {
                    lastImage = getFrame(n - 1);
                } else {
                    lastImage = null;
                }
            }

            if (lastImage != null) {
                int[] prev = ((DataBufferInt) lastImage.getRaster().getDataBuffer()).getData();
                System.arraycopy(prev, 0, dest, 0, width * height);

                if (lastDispose == 2) {
                    Graphics2D g = image.createGraphics();
                    Color c = null;
                    if (transparency) {
                        c = new Color(0, 0, 0, 0);
                    } else {
                        c = new Color(lastBgColor);
                    }
                    g.setColor(c);
                    g.setComposite(AlphaComposite.Src);
                    g.fill(lastRect);
                    g.dispose();
                }
            }
        }

        int pass = 1;
        int inc = 8;
        int iline = 0;
        for (int i = 0; i < ih; i++) {
            int line = i;
            if (interlace) {
                if (iline >= ih) {
                    pass++;
                    switch (pass) {
                        case 2:
                            iline = 4;
                            break;
                        case 3:
                            iline = 2;
                            inc = 4;
                            break;
                        case 4:
                            iline = 1;
                            inc = 2;
                    }
                }
                line = iline;
                iline += inc;
            }
            line += iy;
            if (line < height) {
                int k = line * width;
                int dx = k + ix;
                int dlim = dx + iw;
                if ((k + width) < dlim) {
                    dlim = k + width;
                }
                int sx = i * iw;
                while (dx < dlim) {
                    int index = (pixels[sx++]) & 0xff;
                    int c = act[index];
                    if (c != 0) {
                        dest[dx] = c;
                    }
                    dx++;
                }
            }
        }
    }

    BufferedImage getFrame(int n) {
        return frames.get(n).image;
    }

    int read(InputStream stream) {
        init();
        in = new BufferedInputStream(stream);
        readHeader();
        if (!err()) readContents();
        if (frameCount == 0) status = STATUS_FORMAT_ERROR;
        return status;
    }

    private void decodeImageData() {
        int NullCode = -1;
        int npix = iw * ih;
        int available, clear, code_mask, code_size, end_of_information, in_code, old_code, bits, code, count, i, datum,
                data_size, first, top, bi, pi;

        if ((pixels == null) || (pixels.length < npix)) {
            pixels = new byte[npix];
        }
        if (prefix == null)
            prefix = new short[MaxStackSize];
        if (suffix == null)
            suffix = new byte[MaxStackSize];
        if (pixelStack == null)
            pixelStack = new byte[MaxStackSize + 1];

        data_size = read();
        if (data_size < 1 || data_size > 8) {
            status = STATUS_FORMAT_ERROR;
            return;
        }
        clear = 1 << data_size;
        end_of_information = clear + 1;
        available = clear + 2;
        old_code = NullCode;
        code_size = data_size + 1;
        code_mask = (1 << code_size) - 1;
        for (code = 0; code < clear; code++) {
            prefix[code] = 0;
            suffix[code] = (byte) code;
        }

        datum = bits = count = first = top = pi = bi = 0;

        for (i = 0; i < npix;) {
            if (top == 0) {
                if (bits < code_size) {
                    if (count == 0) {
                        count = readBlock();
                        if (count <= 0)
                            break;
                        bi = 0;
                    }
                    datum += ((block[bi]) & 0xff) << bits;
                    bits += 8;
                    bi++;
                    count--;
                    continue;
                }

                code = datum & code_mask;
                datum >>= code_size;
                bits -= code_size;

                if ((code > available) || (code == end_of_information))
                    break;
                if (code == clear) {
                    code_size = data_size + 1;
                    code_mask = (1 << code_size) - 1;
                    available = clear + 2;
                    old_code = NullCode;
                    continue;
                }
                if (old_code == NullCode) {
                    pixelStack[top++] = suffix[code];
                    old_code = code;
                    first = code;
                    continue;
                }
                in_code = code;
                if (code == available) {
                    pixelStack[top++] = (byte) first;
                    code = old_code;
                }
                while (code > clear) {
                    pixelStack[top++] = suffix[code];
                    code = prefix[code];
                }
                first = (suffix[code]) & 0xff;

                if (available >= MaxStackSize) {
                    pixelStack[top++] = (byte) first;
                    continue;
                }
                pixelStack[top++] = (byte) first;
                prefix[available] = (short) old_code;
                suffix[available] = (byte) first;
                available++;
                if (((available & code_mask) == 0) && (available < MaxStackSize)) {
                    code_size++;
                    code_mask += available;
                }
                old_code = in_code;
            }

            top--;
            pixels[pi++] = pixelStack[top];
            i++;
        }

        for (i = pi; i < npix; i++) {
            pixels[i] = 0;
        }
    }

    private boolean err() {
        return status != STATUS_OK;
    }

    private void init() {
        status = STATUS_OK;
        frameCount = 0;
        frames = new ArrayList<>();
        gct = null;
        lct = null;
    }

    private int read() {
        int curByte = 0;
        try {
            curByte = in.read();
            if (curByte < 0) status = STATUS_FORMAT_ERROR;
        } catch (IOException e) {
            status = STATUS_FORMAT_ERROR;
        }
        return curByte;
    }

    private int readBlock() {
        blockSize = read();
        int n = 0;
        if (blockSize > 0) {
            try {
                int count = 0;
                while (n < blockSize) {
                    count = in.read(block, n, blockSize - n);
                    if (count == -1)
                        break;
                    n += count;
                }
            } catch (IOException e) {
                status = STATUS_FORMAT_ERROR;
            }

            if (n < blockSize) {
                status = STATUS_FORMAT_ERROR;
            }
        }
        return n;
    }

    private int[] readColorTable(int ncolors) {
        int nbytes = 3 * ncolors;
        int[] tab = null;
        byte[] c = new byte[nbytes];
        int n = 0;
        try {
            n = in.read(c);
        } catch (IOException e) {
            status = STATUS_FORMAT_ERROR;
        }
        if (n < nbytes) {
            status = STATUS_FORMAT_ERROR;
        } else {
            tab = new int[256];
            int i = 0;
            int j = 0;
            while (i < ncolors) {
                int r = (c[j++]) & 0xff;
                int g = (c[j++]) & 0xff;
                int b = (c[j++]) & 0xff;
                tab[i++] = 0xff000000 | (r << 16) | (g << 8) | b;
            }
        }
        return tab;
    }

    private void readContents() {
        boolean done = false;
        while (!(done || err())) {
            int code = read();
            switch (code) {
                case 0x2C:
                    readImage();
                    break;

                case 0x21:
                    code = read();
                    switch (code) {
                        case 0xf9:
                            readGraphicControlExt();
                            break;

                        default:
                            skip();
                    }
                    break;

                case 0x3b:
                    done = true;
                    break;

                case 0x00:
                    break;

                default:
                    status = STATUS_FORMAT_ERROR;
            }
        }
    }

    private void readGraphicControlExt() {
        read();
        int packed = read();
        dispose = (packed & 0x1c) >> 2;
        if (dispose == 0) {
            dispose = 1;
        }
        transparency = (packed & 1) != 0;
        delay = readShort() * 10;
        transIndex = read();
        read();
    }

    private void readHeader() {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            builder.append((char) read());
        }
        if (!builder.toString().startsWith("GIF")) {
            status = STATUS_FORMAT_ERROR;
            return;
        }

        readLSD();
        if (!ImageUtils.acceptsSize(width, height, 1)) {
            status = STATUS_FORMAT_ERROR;
            return;
        }
        if (gctFlag && !err()) {
            gct = readColorTable(gctSize);
            if (!err()) bgColor = gct[bgIndex];
        }
    }

    private void readImage() {
        ix = readShort();
        iy = readShort();
        iw = readShort();
        ih = readShort();
        if (Thread.currentThread().isInterrupted() || ix < 0 || iy < 0 || iw < 1 || ih < 1 ||
                ix + iw > width || iy + ih > height || !ImageUtils.acceptsSize(width, height, frameCount + 1)) {
            status = STATUS_FORMAT_ERROR;
            return;
        }

        int packed = read();
        lctFlag = (packed & 0x80) != 0;
        interlace = (packed & 0x40) != 0;

        lctSize = 2 << (packed & 7);

        if (lctFlag) {
            lct = readColorTable(lctSize);
            act = lct;
        } else {
            act = gct;
            if (bgIndex == transIndex)
                bgColor = 0;
        }
        if (act == null || err()) {
            status = STATUS_FORMAT_ERROR;
            return;
        }
        int save = 0;
        if (transparency) {
            save = act[transIndex];
            act[transIndex] = 0;
        }

        if (err())
            return;

        decodeImageData();
        skip();

        if (err())
            return;

        frameCount++;

        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);

        setPixels();

        frames.add(new GifFrame(image, delay));

        if (transparency) {
            act[transIndex] = save;
        }
        resetFrame();
    }

    private void readLSD() {
        width = readShort();
        height = readShort();

        int packed = read();
        gctFlag = (packed & 0x80) != 0;

        gctSize = 2 << (packed & 7);

        bgIndex = read();
        read();
    }

    private int readShort() {
        return read() | (read() << 8);
    }

    private void resetFrame() {
        lastDispose = dispose;
        lastRect = new Rectangle(ix, iy, iw, ih);
        lastImage = image;
        lastBgColor = bgColor;
        dispose = 0;
        transparency = false;
        delay = 0;
        lct = null;
    }

    private void skip() {
        do {
            readBlock();
        } while ((blockSize > 0) && !err());
    }
}
