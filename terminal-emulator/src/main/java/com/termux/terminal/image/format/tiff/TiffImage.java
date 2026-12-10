package com.termux.terminal.image.format.tiff;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

////
/// `Tiff` image.
///
/// #### Supported
/// - Byte Orders: Little-Endian (`II`) and Big-Endian (`MM`)
/// - Compression: Uncompressed (`1`), JPEG (`7`, including `JPEGTables` tag `347`), and PackBits (`32773`)
/// - Samples & Bit Depths:
///   - 1, 2, 4, 8, and 16-bit bilevel/grayscale (`SamplesPerPixel=1`, `PhotometricInterpretation=0|1`)
///   - 8 and 16-bit grayscale with extra/alpha channel (`SamplesPerPixel=2`, `PhotometricInterpretation=0|1`;
///     uncompressed/PackBits)
///   - 8 and 16-bit RGB/RGBA (`SamplesPerPixel=3|4`, `PhotometricInterpretation=2`, Uncompressed/PackBits)
///   - 8-bit 1-channel grayscale or 3-channel RGB/YCbCr JPEG (`Compression=7`, `SamplesPerPixel=1|3`,
///     `PhotometricInterpretation=0|1|2|6`)
/// - Bit Fill Order: MSB-to-LSB (`FillOrder=1`) and LSB-to-MSB (`2`)
/// - Alpha Handling: Associated/Premultiplied (`ExtraSamples=1`), Unassociated (`2`), and
///   Unspecified/Non-alpha (`0` or omitted)
/// - Layout & Options: Single-strip and multi-strip chunky planar (`PlanarConfiguration=1`) images,
///   `BitmapFactory.Options.inJustDecodeBounds`, `inSampleSize`, and `Bitmap.Config.RGB_565`
///
/// #### Unsupported
/// - Compression: LZW (`5`), Deflate/ZIP (`8`, `32946`), legacy OJPEG (`6`), and CCITT Group 3/4 (`2`, `3`, `4`)
/// - Bit Depths & Color Spaces: 32/64-bit integer or float samples, 2/4-channel JPEG-in-TIFF
///   (`Compression=7` with `SamplesPerPixel=2|4`), palette/indexed (`3`), CMYK (`5`), CIELab (`8`),
///   and ICC color profiles
/// - Layout & Variants: Tiled TIFFs (`TileWidth`/`TileLength`), separate planes (`PlanarConfiguration=2`),
///   EXIF `Orientation` transforms, multi-page IFDs beyond the first page, and BigTIFF (`version 43`)
///
/// **See Also:**
/// - https://en.wikipedia.org/wiki/TIFF
/// - https://www.itu.int/itudoc/itu-t/com16/tiff-fx/docs/tiff6.pdf
////
public class TiffImage {

    private static final int TYPE_BYTE = 1;
    private static final int TYPE_SHORT = 3;
    private static final int TYPE_LONG = 4;
    private static final int TYPE_UNDEFINED = 7;

    private static final int COMPRESSION_NONE = 1;
    private static final int COMPRESSION_JPEG = 7;
    private static final int COMPRESSION_PACKBITS = 32773;

    /// Adobe APP14 marker with color transform = 0 (untransformed RGB)
    private static final byte[] ADOBE_APP14_RGB = new byte[]{
        (byte) 0xFF, (byte) 0xEE, 0x00, 0x0E,
        0x41, 0x64, 0x6F, 0x62, 0x65, // "Adobe"
        0x00, 0x64,                   // Version 100
        0x00, 0x00,                   // Flags0
        0x00, 0x00,                   // Flags1
        0x00                          // Color transform: 0 = Unknown/RGB
    };



    // Is TIFF image `byte[]`.
    public static boolean isTiff(byte[] image, int offset, int length) {
        if (image == null || offset < 0 || length < 4 || (long) offset + length > image.length) {
            return false;
        }

        int b0 = image[offset] & 0xFF;
        int b1 = image[offset + 1] & 0xFF;
        int b2 = image[offset + 2] & 0xFF;
        int b3 = image[offset + 3] & 0xFF;

        // 0x2A (42) is Standard TIFF and 0x2B (43) is BigTIFF, latter is not supported currently.

        // Little-endian TIFF: `II` + 0x2A00 (`49 49 2A 00`)
        if (b0 == 0x49 && b1 == 0x49 && b2 == 0x2A && b3 == 0x00) {
            return true;
        }

        // Big-endian TIFF: `MM` + 0x002A (`4D 4D 00 2A`)
        if (b0 == 0x4D && b1 == 0x4D && b2 == 0x00 && b3 == 0x2A) {
            return true;
        }

        return false;
    }

    // Decode TIFF image `byte[]`.
    public static Bitmap decodeByteArray(byte[] image, int offset, int length, BitmapFactory.Options options) {
        if (image == null || offset < 0 || length <= 0 || (long) offset + length > image.length) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid image byte array bounds",
                "offset", offset,
                "length", length,
                "imageLength", image != null ? image.length : -1
            ));
        }
        if (length < 8) {
            throw new IllegalArgumentException(getErrorMessage(
                "TIFF data too short",
                "length", length,
                "minLength", 8
            ));
        }

        ByteBuffer tiff = ByteBuffer.wrap(image, offset, length).slice();

        int endian = readUInt16(tiff);
        if (endian == 0x4949) {
            tiff.order(ByteOrder.LITTLE_ENDIAN);
        } else if (endian == 0x4D4D) {
            tiff.order(ByteOrder.BIG_ENDIAN);
        } else {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid TIFF byte order",
                "endian", "0x" + Integer.toHexString(endian)
            ));
        }

        int magic = readUInt16(tiff);
        if (magic != 42) {
            throw new IllegalArgumentException(getErrorMessage(
                "Not a valid TIFF header",
                "magic", magic,
                "expected", 42
            ));
        }

        long firstIfdOffsetLong = readUInt32(tiff);
        if (firstIfdOffsetLong < 8 || firstIfdOffsetLong > length - 2L) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid first IFD offset",
                "firstIfdOffset", firstIfdOffsetLong,
                "length", length
            ));
        }

        int firstIfdOffset = (int) firstIfdOffsetLong;
        tiff.position(firstIfdOffset);
        int numEntries = readUInt16(tiff);

        long ifdSize = 2L + (long) numEntries * 12L + 4L;
        if (firstIfdOffsetLong + ifdSize > length) {
            throw new IllegalArgumentException(getErrorMessage(
                "Truncated IFD table",
                "firstIfdOffset", firstIfdOffsetLong,
                "ifdSize", ifdSize,
                "length", length
            ));
        }

        int width = -1;
        int height = -1;
        int compression = COMPRESSION_NONE;
        int photometric = -1;
        int fillOrder = 1; // MSB-to-LSB (1, default), LSB-to-MSB (2).
        int samplesPerPixel = 1;
        int planarConfiguration = 1;
        int rowsPerStrip = -1;
        int extraSampleType = -1; // unset (-1), unspecified (0), associated alpha (1), unassociated alpha (2).

        int[] bitsPerSample = null;
        int[] stripOffsets = null;
        int[] stripByteCounts = null;
        byte[] jpegTables = null;

        for (int i = 0; i < numEntries; i++) {
            int tag = readUInt16(tiff);
            int type = readUInt16(tiff);
            long count = readUInt32(tiff);
            int valueFieldPos = tiff.position();
            int rawValueOrOffset = tiff.getInt();

            switch (tag) {
                case 256: // ImageWidth
                    width = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "ImageWidth");
                    break;
                case 257: // ImageLength
                    height = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "ImageLength");
                    break;
                case 258: // BitsPerSample
                    bitsPerSample = readIntValues(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "BitsPerSample");
                    break;
                case 259: // Compression
                    compression = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "Compression");
                    break;
                case 262: // PhotometricInterpretation
                    photometric = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "PhotometricInterpretation");
                    break;
                case 266: // FillOrder
                    fillOrder = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "FillOrder");
                    break;
                case 273: // StripOffsets
                    stripOffsets = readIntValues(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "StripOffsets");
                    break;
                case 277: // SamplesPerPixel
                    samplesPerPixel = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "SamplesPerPixel");
                    break;
                case 278: // RowsPerStrip
                    long rowsPerStripArg = readScalarUInt32Value(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "RowsPerStrip");
                    if (rowsPerStripArg <= 0) {
                        throw new IllegalArgumentException(getErrorMessage("Invalid RowsPerStrip", "rowsPerStrip", rowsPerStripArg));
                    }
                    rowsPerStrip = (rowsPerStripArg > Integer.MAX_VALUE) ? Integer.MAX_VALUE : (int) rowsPerStripArg;
                    break;
                case 279: // StripByteCounts
                    stripByteCounts = readIntValues(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "StripByteCounts");
                    break;
                case 284: // PlanarConfiguration
                    planarConfiguration = readScalarIntValue(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "PlanarConfiguration");
                    break;
                case 338: // ExtraSamples
                    int[] extraSamples = readIntValues(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "ExtraSamples");
                    if (extraSamples.length > 0) {
                        extraSampleType = extraSamples[0];
                    }
                    break;
                case 347: // JPEGTables
                    if (count > 0) {
                        jpegTables = readByteValues(tiff, type, count, valueFieldPos, rawValueOrOffset, length, "JPEGTables");
                    }
                    break;
                default:
                    break;
            }
        }

        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid TIFF dimensions",
                "width", width,
                "height", height
            ));
        }

        if (compression != COMPRESSION_NONE &&
            compression != COMPRESSION_JPEG &&
            compression != COMPRESSION_PACKBITS) {
            throw new IllegalArgumentException(getErrorMessage(
                "Unsupported TIFF compression",
                "compression", compression
            ));
        }

        if (samplesPerPixel != 1 // Usually for bilevel, grayscale, and palette-color images.
            && samplesPerPixel != 2 // Usually for grayscale with alpha.
            && samplesPerPixel != 3 // Usually for RGB images.
            && samplesPerPixel != 4) { // Usually for RGBA or CMYK.
            throw new IllegalArgumentException(getErrorMessage(
                "Unsupported SamplesPerPixel",
                "samplesPerPixel", samplesPerPixel
            ));
        }

        if (planarConfiguration != 1) {
            throw new IllegalArgumentException(getErrorMessage(
                "Only chunky planar configuration is supported",
                "planarConfiguration", planarConfiguration
            ));
        }

        if (fillOrder != 1 && fillOrder != 2) {
            throw new IllegalArgumentException(getErrorMessage(
                "Unsupported FillOrder",
                "fillOrder", fillOrder
            ));
        }

        if (stripOffsets == null || stripByteCounts == null || stripOffsets.length == 0 ||
            stripOffsets.length != stripByteCounts.length) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid strip offset/count tags",
                "stripOffsetsLength", stripOffsets != null ? stripOffsets.length : -1,
                "stripByteCountsLength", stripByteCounts != null ? stripByteCounts.length : -1
            ));
        }

        int bitDepth = resolveBitDepth(bitsPerSample, samplesPerPixel, width, height, stripByteCounts, compression);

        if (compression == COMPRESSION_JPEG) {
            if (bitDepth != 8) {
                throw new IllegalArgumentException(getErrorMessage(
                    "JPEG-in-TIFF only supports 8-bit samples",
                    "bitDepth", bitDepth
                ));
            }
            if (samplesPerPixel != 1 && samplesPerPixel != 3) {
                throw new IllegalArgumentException(getErrorMessage(
                    "JPEG-in-TIFF only supports 1 or 3 samples per pixel",
                    "samplesPerPixel", samplesPerPixel
                ));
            }
        }

        if (photometric == -1) {
            if (samplesPerPixel == 1 || samplesPerPixel == 2) {
                photometric = (bitDepth == 1) ? 0 : 1;
            } else {
                photometric = 2;
            }
        }

        if (samplesPerPixel == 1 || samplesPerPixel == 2) {
            if (photometric != 0 && photometric != 1) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Unsupported grayscale/bilevel photometric",
                    "photometric", photometric
                ));
            }
        } else if (compression == COMPRESSION_JPEG) {
            // JPEG-in-TIFF typically uses YCbCr (6) or RGB (2).
            if (photometric != 2 && photometric != 6) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Unsupported JPEG photometric",
                    "photometric", photometric
                ));
            }
        } else if (photometric != 2) {
            throw new IllegalArgumentException(getErrorMessage(
                "Unsupported RGB photometric",
                "photometric", photometric
            ));
        }

        boolean useAlphaChannel = false;
        boolean isPremultipliedAlpha = false;
        if (samplesPerPixel == 2 || samplesPerPixel == 4) {
            if (extraSampleType == 1) {
                useAlphaChannel = true;
                isPremultipliedAlpha = true;
            } else if (extraSampleType == 2) {
                useAlphaChannel = true;
            } else if (extraSampleType == 0 || extraSampleType == -1) {
                // If Unspecified/missing extra sample, then assume non-alpha.
            } else {
                throw new IllegalArgumentException(getErrorMessage(
                    "Unsupported ExtraSamples value",
                    "extraSampleType", extraSampleType
                ));
            }
        }

        int sampleSize = 1;
        Bitmap.Config preferredConfig = Bitmap.Config.ARGB_8888;
        if (options != null) {
            options.outWidth = width;
            options.outHeight = height;
            options.outMimeType = "image/tiff";

            if (options.inJustDecodeBounds) {
                return null;
            }

            sampleSize = Math.max(1, options.inSampleSize);
            if (options.inPreferredConfig != null) {
                preferredConfig = options.inPreferredConfig;
            }
        }

        int outWidth = (int) (((long) width + sampleSize - 1L) / sampleSize);
        int outHeight = (int) (((long) height + sampleSize - 1L) / sampleSize);

        long pixelCount = (long) outWidth * outHeight;
        if (pixelCount <= 0 || pixelCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "Output image is too large",
                "outWidth", outWidth,
                "outHeight", outHeight,
                "pixelCount", pixelCount
            ));
        }

        long tiffStart = offset;
        long tiffEnd = (long) offset + length;

        if (compression == COMPRESSION_JPEG) {
            return decodeJpegStrips(image, tiffStart, tiffEnd,
                width, height, rowsPerStrip,
                stripOffsets, stripByteCounts, jpegTables,
                photometric, samplesPerPixel, sampleSize, outWidth, outHeight, preferredConfig);
        }

        int rowStrideBytes = computeRowStrideBytes(width, samplesPerPixel, bitDepth);
        int[] pixels = new int[(int) pixelCount];
        int srcRow = 0;

        int maxSampleValue = (1 << bitDepth) - 1;
        boolean lsbFirst = (fillOrder == 2);
        boolean isBigEndian = (tiff.order() == ByteOrder.BIG_ENDIAN);

        for (int s = 0; s < stripOffsets.length && srcRow < height; s++) {
            int stripOffset = stripOffsets[s];
            int stripByteCount = stripByteCounts[s];

            if (stripOffset < 0 || stripByteCount <= 0) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Invalid strip metadata",
                    "stripIndex", s,
                    "stripOffset", stripOffset,
                    "stripByteCount", stripByteCount
                ));
            }

            long stripStartLong = tiffStart + (long) stripOffset;
            long stripEndLong = stripStartLong + (long) stripByteCount;
            if (stripStartLong < tiffStart || stripEndLong > tiffEnd || stripEndLong < stripStartLong) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Strip points outside TIFF data",
                    "stripIndex", s,
                    "stripStart", stripStartLong,
                    "stripEnd", stripEndLong,
                    "tiffStart", tiffStart,
                    "tiffEnd", tiffEnd
                ));
            }

            int remainingRows = height - srcRow;
            int rowsToRead;
            byte[] rowSource;
            int rowSourceBase;

            if (compression == COMPRESSION_NONE) {
                int availableRows = stripByteCount / rowStrideBytes;
                if (availableRows <= 0) {
                    throw new IllegalArgumentException(getErrorMessage(
                        "Strip byte count too small for one row",
                        "stripIndex", s,
                        "stripByteCount", stripByteCount,
                        "rowStrideBytes", rowStrideBytes,
                        "availableRows", availableRows
                    ));
                }

                if (rowsPerStrip > 0) {
                    rowsToRead = Math.min(rowsPerStrip, remainingRows);
                    if (availableRows < rowsToRead) {
                        throw new IllegalArgumentException(getErrorMessage(
                            "Strip data is truncated",
                            "stripIndex", s,
                            "availableRows", availableRows,
                            "rowsToRead", rowsToRead
                        ));
                    }
                } else {
                    // When RowsPerStrip is omitted on a single-strip image, read the full remaining height
                    // rather than letting trailing strip alignment padding inflate the row count.
                    if (stripOffsets.length == 1) {
                        rowsToRead = remainingRows;
                        if (availableRows < rowsToRead) {
                            throw new IllegalArgumentException(getErrorMessage(
                                "Strip data is truncated",
                                "stripIndex", s,
                                "availableRows", availableRows,
                                "rowsToRead", rowsToRead
                            ));
                        }
                    } else {
                        rowsToRead = Math.min(availableRows, remainingRows);
                    }
                }

                int neededStripBytes = checkedMultiply(rowsToRead, rowStrideBytes, "strip byte size");
                if (lsbFirst) {
                    rowSource = new byte[neededStripBytes];
                    System.arraycopy(image, (int) stripStartLong, rowSource, 0, neededStripBytes);
                    reverseBitsInRange(rowSource, 0, neededStripBytes);
                    rowSourceBase = 0;
                } else {
                    rowSource = image;
                    rowSourceBase = (int) stripStartLong;
                }
            } else {
                rowsToRead = (rowsPerStrip > 0) ? Math.min(rowsPerStrip, remainingRows) : remainingRows;
                int expectedStripBytes = checkedMultiply(rowsToRead, rowStrideBytes, "decompressed strip size");
                rowSource = decompressPackBits(image, (int) stripStartLong, stripByteCount, expectedStripBytes);
                if (lsbFirst) {
                    reverseBitsInRange(rowSource, 0, rowSource.length);
                }
                rowSourceBase = 0;
            }

            for (int row = 0; row < rowsToRead; row++) {
                int srcY = srcRow + row;
                if ((srcY % sampleSize) != 0) {
                    continue;
                }

                int dstY = srcY / sampleSize;
                int dstRowOffset = dstY * outWidth;
                int rowBase = rowSourceBase + row * rowStrideBytes;

                for (int dstX = 0; dstX < outWidth; dstX++) {
                    int srcX = dstX * sampleSize;
                    int argb;

                    if (samplesPerPixel == 1 || samplesPerPixel == 2) {
                        int gray;
                        int a = 0xFF;

                        if (bitDepth == 16) {
                            int sampleBase = rowBase + srcX * samplesPerPixel * 2;
                            gray = scaleUInt16To8(readUInt16FromArray(rowSource, sampleBase, isBigEndian));
                            if (samplesPerPixel == 2 && useAlphaChannel) {
                                a = scaleUInt16To8(readUInt16FromArray(rowSource, sampleBase + 2, isBigEndian));
                            }
                        } else if (bitDepth == 8) {
                            int sampleBase = rowBase + srcX * samplesPerPixel;
                            gray = rowSource[sampleBase] & 0xFF;
                            if (samplesPerPixel == 2 && useAlphaChannel) {
                                a = rowSource[sampleBase + 1] & 0xFF;
                            }
                        } else {
                            int bitOffset = srcX * bitDepth;
                            int packedByte = rowSource[rowBase + (bitOffset >> 3)] & 0xFF;
                            int intraByteBit = bitOffset & 7;
                            int shift = 8 - bitDepth - intraByteBit;
                            int rawSample = (packedByte >>> shift) & maxSampleValue;
                            gray = (rawSample * 255 + (maxSampleValue / 2)) / maxSampleValue;
                        }

                        if (photometric == 0) {
                            gray = 255 - gray;
                        }

                        if (isPremultipliedAlpha) {
                            gray = unpremultiplyComponent(gray, a);
                        }

                        argb = (a << 24) | (gray << 16) | (gray << 8) | gray;
                    } else {
                        int bytesPerSample = (bitDepth == 16) ? 2 : 1;
                        int pixelBase = rowBase + srcX * samplesPerPixel * bytesPerSample;
                        int r;
                        int g;
                        int b;
                        int a;

                        if (bitDepth == 16) {
                            r = scaleUInt16To8(readUInt16FromArray(rowSource, pixelBase, isBigEndian));
                            g = scaleUInt16To8(readUInt16FromArray(rowSource, pixelBase + 2, isBigEndian));
                            b = scaleUInt16To8(readUInt16FromArray(rowSource, pixelBase + 4, isBigEndian));
                            a = useAlphaChannel ? scaleUInt16To8(readUInt16FromArray(rowSource, pixelBase + 6, isBigEndian)) : 0xFF;
                        } else {
                            r = rowSource[pixelBase] & 0xFF;
                            g = rowSource[pixelBase + 1] & 0xFF;
                            b = rowSource[pixelBase + 2] & 0xFF;
                            a = useAlphaChannel ? (rowSource[pixelBase + 3] & 0xFF) : 0xFF;
                        }

                        if (isPremultipliedAlpha) {
                            r = unpremultiplyComponent(r, a);
                            g = unpremultiplyComponent(g, a);
                            b = unpremultiplyComponent(b, a);
                        }

                        argb = (a << 24) | (r << 16) | (g << 8) | b;
                    }

                    pixels[dstRowOffset + dstX] = argb;
                }
            }

            srcRow += rowsToRead;
        }

        if (srcRow < height) {
            throw new IllegalArgumentException(getErrorMessage(
                "Incomplete TIFF strip data",
                "decodedRows", srcRow,
                "expectedRows", height
            ));
        }

        Bitmap bitmap = Bitmap.createBitmap(pixels, outWidth, outHeight, Bitmap.Config.ARGB_8888);
        if (preferredConfig == Bitmap.Config.RGB_565) {
            Bitmap converted = bitmap.copy(Bitmap.Config.RGB_565, false);
            bitmap.recycle();
            return converted;
        }

        return bitmap;
    }



    private static int computeRowStrideBytes(int width, int samplesPerPixel, int bitDepth) {
        long bitsPerRow = checkedMultiplyLong(
            checkedMultiplyLong(width, samplesPerPixel, "row samples"),
            bitDepth,
            "row bits"
        );

        long bytesPerRow = (bitsPerRow + 7L) / 8L;
        if (bytesPerRow <= 0 || bytesPerRow > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid row stride",
                "width", width,
                "samplesPerPixel", samplesPerPixel,
                "bitDepth", bitDepth,
                "bytesPerRow", bytesPerRow
            ));
        }

        return (int) bytesPerRow;
    }

    private static int resolveBitDepth(int[] bitsPerSample, int samplesPerPixel,
                                       int width, int height, int[] stripByteCounts, int compression) {
        if (bitsPerSample == null || bitsPerSample.length == 0) {
            long totalStripBytes = -1L;

            if (compression == COMPRESSION_NONE) {
                totalStripBytes = 0L;
                for (int i = 0; i < stripByteCounts.length; i++) {
                    int count = stripByteCounts[i];
                    if (count <= 0) {
                        throw new IllegalArgumentException(getErrorMessage(
                            "Invalid StripByteCounts entry",
                            "index", i,
                            "stripByteCount", count
                        ));
                    }
                    if (Long.MAX_VALUE - totalStripBytes < count) {
                        throw new IllegalArgumentException(getErrorMessage(
                            "StripByteCounts total is too large",
                            "totalStripBytes", totalStripBytes,
                            "nextCount", count
                        ));
                    }
                    totalStripBytes += count;
                }

                // Under TIFF 6.0 spec, omitted BitsPerSample defaults to 1-bit bilevel (or 8-bit
                // for multi-sample/grayscale), infer from uncompressed byte size.
                int[] candidateDepths = (samplesPerPixel == 1) ? new int[]{1, 8} : new int[]{8};
                int exactMatch = -1;
                int exactMatchesCount = 0;
                int paddedMatch = -1;
                int paddedMatchesCount = 0;

                for (int candidate : candidateDepths) {
                    long rowBytes = computeRowStrideBytes(width, samplesPerPixel, candidate);
                    long expectedBytes = checkedMultiplyLong(rowBytes, height, "expected image byte size");
                    if (totalStripBytes == expectedBytes) {
                        exactMatch = candidate;
                        exactMatchesCount++;
                    } else if (matchesExpectedUncompressedSize(totalStripBytes, expectedBytes, stripByteCounts.length)) {
                        paddedMatch = candidate;
                        paddedMatchesCount++;
                    }
                }

                if (exactMatchesCount == 1) {
                    return exactMatch;
                }
                if (exactMatchesCount == 0 && paddedMatchesCount == 1) {
                    return paddedMatch;
                }
                // Under TIFF 6.0 spec, omitted BitsPerSample defaults to 1-bit bilevel when size
                // inference is ambiguous or extra trailing padding is present.
                if (samplesPerPixel == 1) {
                    return 1;
                }
            } else if (compression == COMPRESSION_JPEG) {
                return 8;
            } else if (compression == COMPRESSION_PACKBITS) {
                // Under TIFF 6.0 spec, omitted BitsPerSample defaults to 1-bit bilevel for single-sample
                // images, and 8-bit for multi-sample images.
                return (samplesPerPixel == 1) ? 1 : 8;
            } else if (samplesPerPixel == 1) {
                // Under TIFF 6.0 spec, omitted BitsPerSample defaults to 1-bit bilevel.
                return 1;
            }

            throw new IllegalArgumentException(getErrorMessage(
                "Missing BitsPerSample",
                "compression", compression,
                "samplesPerPixel", samplesPerPixel,
                "totalStripBytes", totalStripBytes
            ));
        }

        if (bitsPerSample.length != 1 && bitsPerSample.length != samplesPerPixel) {
            throw new IllegalArgumentException(getErrorMessage(
                "BitsPerSample count does not match SamplesPerPixel",
                "bitsPerSampleLength", bitsPerSample.length,
                "samplesPerPixel", samplesPerPixel
            ));
        }

        int bitDepth = bitsPerSample[0];
        for (int i = 0; i < bitsPerSample.length; i++) {
            int bits = bitsPerSample[i];
            if (bits != bitDepth) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Mixed BitsPerSample values are not supported",
                    "index", i,
                    "value", bits,
                    "expected", bitDepth
                ));
            }
        }

        if (samplesPerPixel == 1) {
            if (bitDepth != 1 && bitDepth != 2 && bitDepth != 4 && bitDepth != 8 && bitDepth != 16) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Unsupported grayscale/bilevel BitsPerSample",
                    "bitDepth", bitDepth
                ));
            }
        } else if (bitDepth != 8 && bitDepth != 16) {
            throw new IllegalArgumentException(getErrorMessage(
                "Only 8-bit or 16-bit multi-channel TIFF samples are supported",
                "bitDepth", bitDepth,
                "samplesPerPixel", samplesPerPixel
            ));
        }

        return bitDepth;
    }

    private static boolean matchesExpectedUncompressedSize(long totalStripBytes, long expectedBytes, int stripCount) {
        if (totalStripBytes < expectedBytes) {
            return false;
        }

        // Allow small trailing strip padding (up to 3 bytes per strip).
        long maxPadding = checkedMultiplyLong(stripCount, 3L, "strip padding allowance");
        long upperBound = (Long.MAX_VALUE - expectedBytes < maxPadding)
            ? Long.MAX_VALUE
            : expectedBytes + maxPadding;

        return totalStripBytes <= upperBound;
    }





    /// Decode JPEG-in-TIFF strips.
    private static Bitmap decodeJpegStrips(byte[] image, long tiffStart, long tiffEnd,
                                           int width, int height, int rowsPerStrip,
                                           int[] stripOffsets, int[] stripByteCounts, byte[] jpegTables,
                                           int photometric, int samplesPerPixel, int sampleSize, int outWidth, int outHeight,
                                           Bitmap.Config preferredConfig) {
        // Prevent integer overflow when allocating the destination ARGB pixel array.
        long pixelsLenLong = (long) outWidth * outHeight;
        if (pixelsLenLong <= 0 || pixelsLenLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "JPEG pixels are too large",
                "outWidth", outWidth,
                "outHeight", outHeight,
                "pixelsLenLong", pixelsLenLong
            ));
        }

        int[] pixels = new int[(int) pixelsLenLong];
        // Reusable per-strip row buffer to avoid allocating a row array for every strip/row.
        int[] stripRowBuffer = null;
        int srcRow = 0;

        for (int s = 0; s < stripOffsets.length && srcRow < height; s++) {
            int stripOffset = stripOffsets[s];
            int stripByteCount = stripByteCounts[s];

            if (stripOffset < 0 || stripByteCount <= 0) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Invalid strip metadata",
                    "stripIndex", s,
                    "stripOffset", stripOffset,
                    "stripByteCount", stripByteCount
                ));
            }

            // Validate strip byte range against the TIFF slice bounds before decoding.
            long stripStartLong = tiffStart + (long) stripOffset;
            long stripEndLong = stripStartLong + (long) stripByteCount;
            if (stripStartLong < tiffStart || stripEndLong > tiffEnd || stripEndLong < stripStartLong) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Strip points outside TIFF data",
                    "stripIndex", s,
                    "stripStart", stripStartLong,
                    "stripEnd", stripEndLong,
                    "tiffStart", tiffStart,
                    "tiffEnd", tiffEnd
                ));
            }

            Bitmap stripBitmap = decodeSingleJpegStrip(image, (int) stripStartLong, stripByteCount,
                jpegTables, photometric, samplesPerPixel);
            if (stripBitmap == null) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Failed to decode JPEG strip",
                    "stripIndex", s,
                    "stripByteCount", stripByteCount
                ));
            }

            try {
                int stripBitmapWidth = stripBitmap.getWidth();
                int stripBitmapHeight = stripBitmap.getHeight();
                if (stripBitmapWidth < width) {
                    throw new IllegalArgumentException(getErrorMessage(
                        "JPEG strip width smaller than image width",
                        "stripIndex", s,
                        "stripWidth", stripBitmapWidth,
                        "imageWidth", width
                    ));
                }

                // Cap decoded strip rows by remaining image height and RowsPerStrip if set.
                int remainingRows = height - srcRow;
                int expectedRows = (rowsPerStrip > 0) ? Math.min(rowsPerStrip, remainingRows) : remainingRows;
                int rowsToRead = Math.min(stripBitmapHeight, expectedRows);

                if (stripRowBuffer == null || stripRowBuffer.length < stripBitmapWidth) {
                    stripRowBuffer = new int[stripBitmapWidth];
                }

                for (int row = 0; row < rowsToRead; row++) {
                    int srcY = srcRow + row;
                    // Skip rows that do not align with the requested `sampleSize` grid.
                    if ((srcY % sampleSize) != 0) {
                        continue;
                    }

                    int dstY = srcY / sampleSize;
                    int dstRowOffset = dstY * outWidth;
                    stripBitmap.getPixels(stripRowBuffer, 0, stripBitmapWidth, 0, row, width, 1);

                    for (int dstX = 0; dstX < outWidth; dstX++) {
                        int srcX = dstX * sampleSize;
                        int argb = stripRowBuffer[srcX];

                        // Invert if grayscale JPEG uses WhiteIsZero (`photometric=0`)
                        if (samplesPerPixel == 1 && photometric == 0) {
                            int gray = 255 - (argb & 0xFF);
                            argb = (0xFF << 24) | (gray << 16) | (gray << 8) | gray;
                        }

                        pixels[dstRowOffset + dstX] = argb;
                    }
                }

                srcRow += rowsToRead;
            } finally {
                // Always release the temporary strip bitmap once its pixels are copied.
                stripBitmap.recycle();
            }
        }

        // Ensure enough rows were decoded to cover the full image height.
        if (srcRow < height) {
            throw new IllegalArgumentException(getErrorMessage(
                "Incomplete JPEG TIFF strip data",
                "decodedRows", srcRow,
                "expectedRows", height
            ));
        }

        Bitmap bitmap = Bitmap.createBitmap(pixels, outWidth, outHeight, Bitmap.Config.ARGB_8888);
        // Convert to `RGB_565` when requested and recycle the intermediate ARGB_8888 bitmap.
        if (preferredConfig == Bitmap.Config.RGB_565) {
            Bitmap converted = bitmap.copy(Bitmap.Config.RGB_565, false);
            bitmap.recycle();
            return converted;
        }

        return bitmap;
    }

    private static Bitmap decodeSingleJpegStrip(byte[] image, int stripStart, int stripByteCount,
                                                byte[] jpegTables, int photometric, int samplesPerPixel) {
        // Decode at native pixel dimensions/config first, downsampling will be done during strip assembly.
        BitmapFactory.Options stripOpts = new BitmapFactory.Options();
        stripOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
        stripOpts.inScaled = false;

        boolean hasTables = (jpegTables != null && jpegTables.length >= 4);
        boolean stripHasDqt = hasJpegQuantizationTable(image, stripStart, stripStart + stripByteCount);

        // Strip trailing End of Image (EOI, `0xFF 0xD9`) and any trailing `0x00` padding immediately
        // following it from the `JPEGTables`, without stripping `0x00` bytes that belong to a
        // segment payload or field.
        int tablesStart = 0;
        int tablesEnd = hasTables ? jpegTables.length : 0;
        if (hasTables) {
            int endNoPad = tablesEnd;
            while (endNoPad > 0 && jpegTables[endNoPad - 1] == 0x00) {
                endNoPad--;
            }
            if (endNoPad >= 2
                && (jpegTables[endNoPad - 2] & 0xFF) == 0xFF
                && (jpegTables[endNoPad - 1] & 0xFF) == 0xD9) {
                tablesEnd = endNoPad - 2;
            }

            // Strip leading Start of Image (SOI, `0xFF 0xD8`) from the `JPEGTables`, as we write
            // SOI (+ optional APP14) below.
            if (tablesEnd >= 2 && (jpegTables[0] & 0xFF) == 0xFF && (jpegTables[1] & 0xFF) == 0xD8) {
                tablesStart = 2;
            }
        }

        // Strip leading Start of Image (SOI, `0xFF 0xD8`) from the strip stream so it can be
        // combined cleanly after headers/tables.
        int dataStart = stripStart;
        int dataLen = stripByteCount;
        if (dataLen >= 2 && (image[dataStart] & 0xFF) == 0xFF && (image[dataStart + 1] & 0xFF) == 0xD8) {
            dataStart += 2;
            dataLen -= 2;
        }

        // `libtiff` RGB JPEG-in-TIFF uses component IDs 'R','G','B' without an Adobe APP14 marker,
        // which `SkJpegCodec` rejects unless Adobe APP14 (transform=0) is present.
        boolean injectAdobeRgb = (photometric == 2 && samplesPerPixel == 3
            && (!hasTables || !hasJpegAdobeApp14(jpegTables, tablesStart, tablesEnd))
            && !hasJpegAdobeApp14(image, dataStart, dataStart + dataLen));

        // Check if self-contained JPEG strip even if `JPEGTables` (347) tag exists.
        // Only attempt standalone direct decode first when JPEGTables is absent or the strip already
        // defines its own DQT (and does not need Adobe APP14 injection), otherwise the strip is an
        // abbreviated stream and direct decode will trigger
        // `libjpeg error 52 <Quantization table 0x00 was not defined> from output_message`
        // error in logcat and `BitmapFactory.decodeByteArray()` will return `null`.
        if ((!hasTables || stripHasDqt) && !injectAdobeRgb) {
            Bitmap direct = BitmapFactory.decodeByteArray(image, stripStart, stripByteCount, stripOpts);
            if (direct != null) return direct;

            // Fallback to decoding up to EOI in case trailing bytes after EOI broke the decoder.
            int trimmedDirectLen = trimAfterJpegEoi(image, stripStart, stripByteCount);
            if (trimmedDirectLen > 0 && trimmedDirectLen < stripByteCount) {
                direct = BitmapFactory.decodeByteArray(image, stripStart, trimmedDirectLen, stripOpts);
                if (direct != null) return direct;
            }
        }

        // Otherwise assemble combined JPEG stream: SOI + [optional Adobe APP14] + [optional tables] + strip scan data.
        int tablesPayloadLen = Math.max(0, tablesEnd - tablesStart);
        if (tablesPayloadLen == 0 && !injectAdobeRgb) {
            return null;
        }

        int headerLen = 2 + (injectAdobeRgb ? ADOBE_APP14_RGB.length : 0);
        long combinedLenLong = (long) headerLen + tablesPayloadLen + dataLen;
        if (combinedLenLong <= 0 || combinedLenLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "JPEG strip is too large",
                "tablesPayloadLen", tablesPayloadLen,
                "dataLen", dataLen,
                "combinedLen", combinedLenLong
            ));
        }

        byte[] combined = new byte[(int) combinedLenLong];
        int pos = 0;
        combined[pos++] = (byte) 0xFF;
        combined[pos++] = (byte) 0xD8;
        if (injectAdobeRgb) {
            System.arraycopy(ADOBE_APP14_RGB, 0, combined, pos, ADOBE_APP14_RGB.length);
            pos += ADOBE_APP14_RGB.length;
        }
        if (tablesPayloadLen > 0) {
            System.arraycopy(jpegTables, tablesStart, combined, pos, tablesPayloadLen);
            pos += tablesPayloadLen;
        }
        System.arraycopy(image, dataStart, combined, pos, dataLen);

        Bitmap merged = BitmapFactory.decodeByteArray(combined, 0, combined.length, stripOpts);
        if (merged != null) return merged;

        // Fallback to decoding combined stream up to EOI in case trailing bytes after EOI broke the decoder.
        int trimmedCombinedLen = trimAfterJpegEoi(combined, 0, combined.length);
        if (trimmedCombinedLen > 0 && trimmedCombinedLen < combined.length) {
            return BitmapFactory.decodeByteArray(combined, 0, trimmedCombinedLen, stripOpts);
        }

        return null;
    }

    /// Has JPEG Define Quantization Table (DQT, `0xFF 0xDB`)
    private static boolean hasJpegQuantizationTable(byte[] buf, int start, int end) {
        if (buf == null) return false;

        // Clamp scan bounds to the buffer range.
        if (start < 0) start = 0;
        if (end > buf.length) end = buf.length;
        if (start >= end) return false;

        int pos = start;
        // Skip leading Start of Image (SOI, `0xFF 0xD8`) if present.
        if (pos + 1 < end && (buf[pos] & 0xFF) == 0xFF && (buf[pos + 1] & 0xFF) == 0xD8) {
            pos += 2;
        }

        while (pos + 1 < end) {
            // Scan forward to the next marker prefix byte.
            while (pos < end && (buf[pos] & 0xFF) != 0xFF) pos++;
            if (pos >= end) return false;

            // Skip any `0xFF` fill bytes before the marker type byte.
            while (pos < end && (buf[pos] & 0xFF) == 0xFF) pos++;
            if (pos >= end) return false;

            int marker = buf[pos++] & 0xFF;
            // Ignore stuffed zero bytes or invalid `0x00` marker payloads rather than treating them
            // as length-prefixed segments.
            if (marker == 0x00) {
                continue;
            }
            // DQT (`0xDB`) found before scan data.
            if (marker == 0xDB) {
                return true;
            }
            // Stop at EOI (`0xD9`) or SOS (`0xDA`) since entropy-coded scan follows SOS.
            if (marker == 0xD9 || marker == 0xDA) {
                return false;
            }
            // Markers without a segment length field (SOI, TEM, RST0..RST7).
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                continue;
            }
            // Read big-endian segment length (includes the 2 length bytes) and advance past the segment.
            if (pos + 1 >= end) return false;
            int segLen = ((buf[pos] & 0xFF) << 8) | (buf[pos + 1] & 0xFF);
            if (segLen < 2 || pos + segLen > end) return false;
            pos += segLen;
        }

        return false;
    }

    /// Trim after JPEG End of Image (EOI, `0xFF 0xD9`).
    private static int trimAfterJpegEoi(byte[] buf, int start, int length) {
        if (buf == null || length < 4 || start < 0 || (long) start + length > buf.length) {
            return length;
        }

        // Skip leading Start of Image (SOI, `0xFF 0xD8`) if present.
        if ((buf[start] & 0xFF) != 0xFF || (buf[start + 1] & 0xFF) != 0xD8) {
            return length;
        }

        int end = start + length;
        int pos = start + 2;

        while (pos + 1 < end) {
            // Scan forward to the next marker prefix byte.
            while (pos < end && (buf[pos] & 0xFF) != 0xFF) pos++;
            if (pos >= end) return length;

            // Skip any `0xFF` fill bytes before the marker type byte.
            while (pos < end && (buf[pos] & 0xFF) == 0xFF) pos++;
            if (pos >= end) return length;

            int marker = buf[pos++] & 0xFF;

            // Return length up to and including End of Image (EOI, `0xFF 0xD9`).
            if (marker == 0xD9) {
                return pos - start;
            }

            if (marker == 0xDA) {
                // Read SOS segment length and skip SOS header before entropy scan.
                if (pos + 1 >= end) return length;
                int sosLen = ((buf[pos] & 0xFF) << 8) | (buf[pos + 1] & 0xFF);
                if (sosLen < 2 || pos + sosLen > end) return length;

                int i = pos + sosLen; // Start of entropy-coded scan data.
                while (i + 1 < end) {
                    // Advance through regular entropy payload bytes until a `0xFF` marker prefix.
                    if ((buf[i] & 0xFF) != 0xFF) {
                        i++;
                        continue;
                    }

                    int next = buf[i + 1] & 0xFF;
                    // Found EOI inside/after scan, return trimmed length including `0xFF 0xD9`.
                    if (next == 0xD9) {
                        return (i + 2) - start;
                    }
                    if (next == 0x00 || (next >= 0xD0 && next <= 0xD7)) {
                        i += 2; // Stuffed byte or RST marker.
                        continue;
                    }
                    if (next == 0xFF) {
                        i++; // Fill byte.
                        continue;
                    }

                    // Any other marker in entropy-coded scan data has no length field or indicates
                    // scan termination/corruption, advance past the 2-byte marker without jumping by length.
                    i += 2;
                }

                return length;
            }

            // Markers without a segment length field (SOI, TEM, RST0..RST7).
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                continue;
            }

            // Read big-endian segment length and advance past the segment.
            if (pos + 1 >= end) return length;
            int segLen = ((buf[pos] & 0xFF) << 8) | (buf[pos + 1] & 0xFF);
            if (segLen < 2 || pos + segLen > end) return length;
            pos += segLen; // segLen includes the 2 length bytes
        }

        return length;
    }

    /// Has JPEG adobe APP14 marker. See also [#ADOBE_APP14_RGB].
    private static boolean hasJpegAdobeApp14(byte[] buf, int start, int end) {
        if (buf == null) return false;

        // Clamp scan bounds to the buffer range.
        if (start < 0) start = 0;
        if (end > buf.length) end = buf.length;
        if (start >= end) return false;

        int pos = start;

        // Skip leading SOI (`0xFF 0xD8`) if present.
        if (pos + 1 < end && (buf[pos] & 0xFF) == 0xFF && (buf[pos + 1] & 0xFF) == 0xD8) {
            pos += 2;
        }

        while (pos + 3 < end) {
            // Scan forward to the next marker prefix byte.
            while (pos < end && (buf[pos] & 0xFF) != 0xFF) pos++;
            if (pos >= end) return false;

            // Skip any `0xFF` fill bytes before the marker type byte.
            while (pos < end && (buf[pos] & 0xFF) == 0xFF) pos++;
            if (pos >= end) return false;

            int marker = buf[pos++] & 0xFF;

            // Ignore stuffed zero bytes or invalid `0x00` marker payloads rather than treating them
            // as length-prefixed segments.
            if (marker == 0x00) {
                continue;
            }

            // Markers without length.
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                continue;
            }

            // EOI or SOS reached before APP14.
            if (marker == 0xD9 || marker == 0xDA) {
                return false;
            }

            // Read big-endian segment length (includes the 2 length bytes).
            if (pos + 1 >= end) return false;
            int segLen = ((buf[pos] & 0xFF) << 8) | (buf[pos + 1] & 0xFF);
            pos += 2;

            // Validate segment length and remaining payload bounds.
            if (segLen < 2) return false;
            int payloadLen = segLen - 2;
            if (pos + payloadLen > end) return false;

            // APP14 with "Adobe" signature.
            if (marker == 0xEE && payloadLen >= 12) {
                if (buf[pos] == 'A' && buf[pos + 1] == 'd' && buf[pos + 2] == 'o'
                    && buf[pos + 3] == 'b' && buf[pos + 4] == 'e') {
                    return true;
                }
            }

            // Advance past this segment's payload to the next marker.
            pos += payloadLen;
        }

        return false;
    }





    /// Decode PackBits-in-TIFF.
    private static byte[] decompressPackBits(byte[] src, int srcOffset, int srcLength, int expectedBytes) {
        byte[] dst = new byte[expectedBytes];
        int srcPos = srcOffset;
        int srcEnd = srcOffset + srcLength;
        int dstPos = 0;

        while (srcPos < srcEnd && dstPos < expectedBytes) {
            byte header = src[srcPos++];

            if (header >= 0) {
                // Header `0...127`: copy the next `(header + 1)` literal bytes verbatim.
                int count = header + 1;
                if (srcPos + count > srcEnd || dstPos + count > expectedBytes) {
                    throw new IllegalArgumentException(getErrorMessage(
                        "Corrupt or overflowing PackBits literal run",
                        "srcPos", srcPos,
                        "count", count,
                        "srcEnd", srcEnd,
                        "dstPos", dstPos,
                        "expectedBytes", expectedBytes
                    ));
                }
                System.arraycopy(src, srcPos, dst, dstPos, count);
                srcPos += count;
                dstPos += count;
            } else if (header != -128) {
                // Header `-127...-1`: repeat the next single byte `(-header + 1)` times.
                // Header `-128` (`0x80`) is a PackBits no-op and is skipped.
                int count = -header + 1;
                if (srcPos >= srcEnd || dstPos + count > expectedBytes) {
                    throw new IllegalArgumentException(getErrorMessage(
                        "Corrupt or overflowing PackBits repeat run",
                        "srcPos", srcPos,
                        "count", count,
                        "srcEnd", srcEnd,
                        "dstPos", dstPos,
                        "expectedBytes", expectedBytes
                    ));
                }
                byte value = src[srcPos++];
                int repeatEnd = dstPos + count;
                while (dstPos < repeatEnd) {
                    dst[dstPos++] = value;
                }
            }
        }

        // Verify the decompressed output produced the exact number of bytes expected for the strip.
        if (dstPos < expectedBytes) {
            throw new IllegalArgumentException(getErrorMessage(
                "Truncated PackBits strip data",
                "decodedBytes", dstPos,
                "expectedBytes", expectedBytes,
                "srcLength", srcLength
            ));
        }

        return dst;
    }





    ////
    /// Unpremultiplies a single 8-bit color channel component by an 8-bit alpha value.
    ///
    /// For non-opaque pixels (`0 < alpha < 255`), scales the component back to straight
    /// (unpremultiplied) space using rounded integer division and clamps the result
    /// to `255`.
    ////
    private static int unpremultiplyComponent(int component, int alpha) {
        if (alpha <= 0) {
            return 0;
        }
        if (alpha >= 255) {
            return component;
        }
        return Math.min(255, (component * 255 + (alpha / 2)) / alpha);
    }

    /// Reverses the bit order (MSB-to-LSB) of each byte within a slice of the given array.
    private static void reverseBitsInRange(byte[] buf, int offset, int length) {
        int end = offset + length;
        for (int i = offset; i < end; i++) {
            buf[i] = (byte) (Integer.reverse(buf[i] & 0xFF) >>> 24);
        }
    }

    /// Rounded scaling from [0..65535] -> [0..255].
    private static int scaleUInt16To8(int value16) {
        return (value16 * 255 + 32767) / 65535;
    }



    private static int checkedMultiply(int a, int b, String label) {
        long product = (long) a * b;

        if (product <= 0 || product > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid " + label,
                "a", a,
                "b", b,
                "product", product
            ));
        }

        return (int) product;
    }

    private static long checkedMultiplyLong(long a, long b, String label) {
        if (a < 0 || b < 0) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid " + label,
                "a", a,
                "b", b
            ));
        }

        if (a == 0 || b == 0) {
            return 0;
        }

        if (a > Long.MAX_VALUE / b) {
            throw new IllegalArgumentException(getErrorMessage(
                label + " is too large",
                "a", a,
                "b", b
            ));
        }

        return a * b;
    }



    private static int typeSize(int type) {
        switch (type) {
            case TYPE_BYTE:
            case TYPE_UNDEFINED:
                return 1;
            case TYPE_SHORT:
                return 2;
            case TYPE_LONG:
                return 4;
            default:
                return -1;
        }
    }

    private static int readUInt16(ByteBuffer buffer) {
        ensureRemaining(buffer, 2, "uint16");
        return buffer.getShort() & 0xFFFF;
    }

    private static int readUInt16FromArray(byte[] buf, int offset, boolean bigEndian) {
        int b0 = buf[offset] & 0xFF;
        int b1 = buf[offset + 1] & 0xFF;
        return bigEndian ? ((b0 << 8) | b1) : ((b1 << 8) | b0);
    }

    private static long readUInt32(ByteBuffer buffer) {
        ensureRemaining(buffer, 4, "uint32");
        return buffer.getInt() & 0xFFFFFFFFL;
    }

    private static byte[] readByteValues(ByteBuffer tiff, int type, long countLong,
                                         int valueFieldPos, int rawValueOrOffset, int tiffLength, String tagName) {
        if (type != TYPE_BYTE && type != TYPE_UNDEFINED) {
            throw new IllegalArgumentException(getErrorMessage(
                "Unsupported TIFF field type",
                "tag", tagName,
                "type", type
            ));
        }

        if (countLong <= 0 || countLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid count",
                "tag", tagName,
                "count", countLong
            ));
        }

        int count = (int) countLong;

        // `ByteBuffer.duplicate()` will share same underlying array, but it resets the new view's
        // byte order to default, so manually set it.
        ByteBuffer src = tiff.duplicate().order(tiff.order());
        if (count <= 4) {
            if (valueFieldPos < 0 || valueFieldPos + 4 > tiffLength) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Inline value out of bounds",
                    "tag", tagName,
                    "valueFieldPos", valueFieldPos,
                    "tiffLength", tiffLength
                ));
            }
            src.position(valueFieldPos);
        } else {
            long dataOffset = rawValueOrOffset & 0xFFFFFFFFL;
            long dataEnd = dataOffset + (long) count;
            if (dataEnd < dataOffset || dataEnd > tiffLength || dataOffset > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Value offset out of bounds",
                    "tag", tagName,
                    "dataOffset", dataOffset,
                    "dataEnd", dataEnd,
                    "tiffLength", tiffLength
                ));
            }
            src.position((int) dataOffset);
        }

        ensureRemaining(src, count, tagName);
        byte[] values = new byte[count];
        src.get(values);
        return values;
    }

    private static int readScalarIntValue(ByteBuffer tiff, int type, long count,
                                          int valueFieldPos, int rawValueOrOffset, int tiffLength, String tagName) {
        int[] values = readIntValues(tiff, type, count, valueFieldPos, rawValueOrOffset, tiffLength, tagName);
        if (values.length != 1) {
            throw new IllegalArgumentException(getErrorMessage(
                tagName + " must have exactly one value",
                "count", values.length
            ));
        }

        return values[0];
    }

    private static long readScalarUInt32Value(ByteBuffer tiff, int type, long count,
                                              int valueFieldPos, int rawValueOrOffset, int tiffLength, String tagName) {
        long[] values = readUInt32Values(tiff, type, count, valueFieldPos, rawValueOrOffset, tiffLength, tagName);
        if (values.length != 1) {
            throw new IllegalArgumentException(getErrorMessage(
                tagName + " must have exactly one value",
                "count", values.length
            ));
        }

        return values[0];
    }

    private static int[] readIntValues(ByteBuffer tiff, int type, long countLong,
                                       int valueFieldPos, int rawValueOrOffset, int tiffLength, String tagName) {
        long[] rawValues = readUInt32Values(tiff, type, countLong, valueFieldPos, rawValueOrOffset, tiffLength, tagName);
        int[] values = new int[rawValues.length];
        for (int i = 0; i < rawValues.length; i++) {
            if (rawValues[i] > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(getErrorMessage(
                    tagName + " value too large",
                    "index", i,
                    "value", rawValues[i],
                    "max", Integer.MAX_VALUE
                ));
            }
            values[i] = (int) rawValues[i];
        }

        return values;
    }

    private static long[] readUInt32Values(ByteBuffer tiff, int type, long countLong,
                                           int valueFieldPos, int rawValueOrOffset, int tiffLength, String tagName) {
        int typeSize = typeSize(type);
        if (typeSize < 0) {
            throw new IllegalArgumentException(getErrorMessage(
                "Unsupported TIFF field type",
                "tag", tagName,
                "type", type
            ));
        }

        if (countLong <= 0 || countLong > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "Invalid count",
                "tag", tagName,
                "count", countLong
            ));
        }

        long totalBytes = countLong * (long) typeSize;
        if (totalBytes > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(getErrorMessage(
                "Field too large",
                "tag", tagName,
                "count", countLong,
                "typeSize", typeSize,
                "totalBytes", totalBytes
            ));
        }

        // `ByteBuffer.duplicate()` will share same underlying array, but it resets the new view's
        // byte order to default, so manually set it.
        ByteBuffer src = tiff.duplicate().order(tiff.order());
        if (totalBytes <= 4L) {
            if (valueFieldPos < 0 || valueFieldPos + 4 > tiffLength) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Inline value out of bounds",
                    "tag", tagName,
                    "valueFieldPos", valueFieldPos,
                    "tiffLength", tiffLength
                ));
            }
            src.position(valueFieldPos);
        } else {
            long dataOffset = rawValueOrOffset & 0xFFFFFFFFL;
            long dataEnd = dataOffset + totalBytes;
            if (dataEnd < dataOffset || dataEnd > tiffLength || dataOffset > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(getErrorMessage(
                    "Value offset out of bounds",
                    "tag", tagName,
                    "dataOffset", dataOffset,
                    "dataEnd", dataEnd,
                    "tiffLength", tiffLength
                ));
            }
            src.position((int) dataOffset);
        }

        int count = (int) countLong;
        long[] values = new long[count];
        for (int i = 0; i < count; i++) {
            switch (type) {
                case TYPE_BYTE:
                case TYPE_UNDEFINED:
                    ensureRemaining(src, 1, tagName);
                    values[i] = src.get() & 0xFFL;
                    break;
                case TYPE_SHORT:
                    ensureRemaining(src, 2, tagName);
                    values[i] = src.getShort() & 0xFFFFL;
                    break;
                case TYPE_LONG:
                    ensureRemaining(src, 4, tagName);
                    values[i] = src.getInt() & 0xFFFFFFFFL;
                    break;
                default:
                    throw new IllegalArgumentException(getErrorMessage(
                        "Unsupported TIFF field type",
                        "tag", tagName,
                        "type", type
                    ));
            }
        }

        return values;
    }

    private static void ensureRemaining(ByteBuffer buffer, int needed, String what) {
        if (buffer.remaining() < needed) {
            throw new IllegalArgumentException(getErrorMessage(
                "Truncated TIFF while reading " + what,
                "remaining", buffer.remaining(),
                "needed", needed
            ));
        }
    }



    private static String getErrorMessage(String message, Object... keyValues) {
        if (message == null) message = "";

        if (keyValues == null || keyValues.length == 0) {
            return message;
        }
        if ((keyValues.length & 1) != 0) {
            return message + ": invalidKeyValuePairs=true, keyValuesLength=" + keyValues.length;
        }

        StringBuilder builder = new StringBuilder(message).append(": ");
        for (int i = 0; i < keyValues.length; i += 2) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(String.valueOf(keyValues[i])).append('=').append(String.valueOf(keyValues[i + 1]));
        }

        return builder.toString();
    }

}
