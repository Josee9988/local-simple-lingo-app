package com.simplelingo.entry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class ImageFormatsTest {

    private static byte[] padded(int... head) {
        byte[] data = new byte[32];
        for (int i = 0; i < head.length; i++) {
            data[i] = (byte) head[i];
        }
        return data;
    }

    @Test
    void recognisesTheSupportedFormatsByTheirFirstBytes() {
        assertThat(ImageFormats.detect(padded(0xFF, 0xD8, 0xFF, 0xE0))).isEqualTo("image/jpeg");
        assertThat(ImageFormats.detect(padded(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A))).isEqualTo("image/png");
        assertThat(ImageFormats.detect(padded('G', 'I', 'F', '8', '9', 'a'))).isEqualTo("image/gif");
        assertThat(ImageFormats.detect(padded('G', 'I', 'F', '8', '7', 'a'))).isEqualTo("image/gif");
        assertThat(ImageFormats.detect(padded('R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'))).isEqualTo("image/webp");
    }

    @Test
    void aRealPngIsRecognised() {
        byte[] png = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGP4z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg==");
        assertThat(ImageFormats.detect(png)).isEqualTo("image/png");
    }

    @Test
    void rejectsEverythingElse() {
        assertThat(ImageFormats.detect(null)).isNull();
        assertThat(ImageFormats.detect(new byte[0])).isNull();
        assertThat(ImageFormats.detect(new byte[] {1, 2, 3})).isNull();
        assertThat(ImageFormats.detect("%PDF-1.7 not an image at all".getBytes())).isNull();
        assertThat(ImageFormats.detect("<svg xmlns='http://www.w3.org/2000/svg'></svg>".getBytes())).isNull();
        assertThat(ImageFormats.detect(padded('R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'A', 'V', 'E'))).isNull();
    }

    @Test
    void theDeclaredTypesAreTheOnesTheBrowserCanShow() {
        assertThat(ImageFormats.SUPPORTED).containsExactlyInAnyOrder("image/jpeg", "image/png", "image/gif", "image/webp");
    }

    @Test
    void notesAndImagesAreGradedInThreeLevelsAndWordsInTwo() {
        assertThat(EntryType.CARD.gradedInThreeLevels()).isFalse();
        assertThat(EntryType.NOTE.gradedInThreeLevels()).isTrue();
        assertThat(EntryType.IMAGE.gradedInThreeLevels()).isTrue();
    }
}
