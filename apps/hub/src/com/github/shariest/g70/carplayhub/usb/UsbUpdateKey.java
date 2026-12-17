package com.github.shariest.g70.carplayhub.usb;

/**
 * Genesis G70 fork: this is the fork's own update key, so only bundles signed for this fork install; upstream
 * (Veloster N) releases are refused. Public half of the USB update key (RSA 2048, X.509 SubjectPublicKeyInfo DER, SHA-256
 * 12b6ddac9a55a2224d669bc201fb7a0048f5fc0983704b1585abcf3e6cd51758). The private half signs manifest.txt
 * (scripts/usb_update.py); it is not in this repository. Distinct from the APK signing key on purpose (UsbBundle).
 */
public final class UsbUpdateKey {
    private UsbUpdateKey() {}
    public static final String DER = "30820122300d06092a864886f70d01010105000382010f003082010a0282010100afcbd5881f87603b3da8bc5e306122dbba6c445dd2708f7360ab52234748b74f5b7aa66e5667256645218eae84e39266a130c134ae686b85a616c06ea6a4dc238ed2a6f044838d1a0b09884a3d1504f4f05ce25cc423ec61ef2274cb775e492bfc9b904a37572a151f8a24dd3cefc7d5b761537fe18cdb8061388e3133680a6fd6bc25ff082a54520f8cb1640423e8839c4a7e509cd48860ce3f83e51d8ae00f7f4a8b3be9c4fba0171cae7d21dda9d7cd2f25a1db821a0d323778eaf3b9417def5f3b2c412d19827026e3f31acce51c5283dd946242bd0aa0295b55e1e14fe21b05b8aa55b29ca829366ff1b110618cd8471acafe8ff15c06cabf6cca64228b0203010001";
}
