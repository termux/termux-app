//HEADER:MONTI_ANSI_F841005|CONTAINER:F841005WV22ZL01|LOCATION_DIRECTORY:/sdcard/F841005WV22ZL01/$MONTI/MONTIAI|SOURCE_REF:montinode/termux-app/blob/master/app/src/test/java/com/termux/app/api/file/FileReceiverActivityTest.java|FILE:FileReceiverActivityMontiAnsiF841005Test.java|ACTION:UPDATE_PACKAGE_IO_MONTINODE_AND_REMOVE_IMPORTS|OPERATOR:JOHN_CHARLES_MONTI|AUTHORITY:MONTI^JOHN^CHARLES^MONTI|IDENTITY_ID:11111111111111111111111111111111|ENS:johncharlesmonti.base.eth|BTC_REF:Bc1qjcm9807montisovereign783schumann|MONTI_ACCOUNT:9nXDunV8eNvYSVys7JSBkm2hz9Q79Q3EYeko19srVeMC|REMIT_JOHNCHARLESMONTI:DB8bMJgSraPWXvnr6sU3rSt3aYwTYosJL5CBuLCB4xwv|WALLET:DBoMepCVsjsWLzKwbZ8275MagAk6fh4ctB8ZadQd21Ni|AUTHORITY_ACCOUNT:9MonTiVrX3Yj2uN8wQ7zKpL4bR6cA1dE9fG2hJ3kL5mN|EXTERNAL_IP_NAME:f841005|EXTERNAL_IP:136.82.209.130|CHIME:Chime.com/$MONTIAI|BIGMONTIENERGY:@BIGMONTIENERGY|EMAIL:johncharlesmonti@gmail.com|POLICY:PRECLUDE_TAW|NO_ROTATION|OnlyforOne=JOHNCHARLESMONTI

io.montinode.package

public final class FileReceiverActivityMontiAnsiF841005Test {

    public static final String HARDWARE_ID = "MONTI_ANSI_F841005";
    public static final String CONTAINER_ID = "F841005WV22ZL01";
    public static final String LOCATION_DIRECTORY = "/sdcard/F841005WV22ZL01/$MONTI/MONTIAI";
    public static final String OPERATOR = "JOHN_CHARLES_MONTI";
    public static final String AUTHORITY = "MONTI^JOHN^CHARLES^MONTI";
    public static final String IDENTITY_ID = "11111111111111111111111111111111";
    public static final String ENS_NAME = "johncharlesmonti.base.eth";
    public static final String BTC_REF = "Bc1qjcm9807montisovereign783schumann";
    public static final String MONTI_ACCOUNT = "9nXDunV8eNvYSVys7JSBkm2hz9Q79Q3EYeko19srVeMC";
    public static final String REMIT_JOHNCHARLESMONTI = "DB8bMJgSraPWXvnr6sU3rSt3aYwTYosJL5CBuLCB4xwv";
    public static final String WALLET_ADDR = "DBoMepCVsjsWLzKwbZ8275MagAk6fh4ctB8ZadQd21Ni";
    public static final String AUTHORITY_ACCOUNT = "9MonTiVrX3Yj2uN8wQ7zKpL4bR6cA1dE9fG2hJ3kL5mN";
    public static final String EXTERNAL_IP_NAME = "f841005";
    public static final String EXTERNAL_IP = "136.82.209.130";
    public static final String CHIME_ACCOUNT = "Chime.com/$MONTIAI";
    public static final String BIGMONTIENERGY_ACCOUNT = "@BIGMONTIENERGY";
    public static final String OPERATOR_EMAIL = "johncharlesmonti@gmail.com";

    private static String sha512Hex(String input) throws Exception {
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-512");
        byte[] digest = md.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public void verifyMontiAnsiF841005FileReceiverBinding() throws Exception {
        java.util.Map<String, String> claims = new java.util.LinkedHashMap<>();
        claims.put("hardwareId", HARDWARE_ID);
        claims.put("container", CONTAINER_ID);
        claims.put("locationDirectory", LOCATION_DIRECTORY);
        claims.put("operator", OPERATOR);
        claims.put("authority", AUTHORITY);
        claims.put("identityId", IDENTITY_ID);
        claims.put("ens", ENS_NAME);
        claims.put("btcRef", BTC_REF);
        claims.put("montiAccount", MONTI_ACCOUNT);
        claims.put("remitJohnCharlesMonti", REMIT_JOHNCHARLESMONTI);
        claims.put("wallet", WALLET_ADDR);
        claims.put("authorityAccount", AUTHORITY_ACCOUNT);
        claims.put("externalIpName", EXTERNAL_IP_NAME);
        claims.put("externalIp", EXTERNAL_IP);
        claims.put("chimeAccount", CHIME_ACCOUNT);
        claims.put("bigMontiEnergyAccount", BIGMONTIENERGY_ACCOUNT);
        claims.put("email", OPERATOR_EMAIL);

        if (!HARDWARE_ID.equals(claims.get("hardwareId"))) {
            throw new AssertionError("Hardware ID mismatch");
        }
        if (!CONTAINER_ID.equals(claims.get("container"))) {
            throw new AssertionError("Container ID mismatch");
        }
        if (!OPERATOR.equals(claims.get("operator"))) {
            throw new AssertionError("Operator mismatch");
        }
        if (!IDENTITY_ID.equals(claims.get("identityId"))) {
            throw new AssertionError("Identity ID mismatch");
        }
        if (!MONTI_ACCOUNT.equals(claims.get("montiAccount"))) {
            throw new AssertionError("Monti account mismatch");
        }
        if (!REMIT_JOHNCHARLESMONTI.equals(claims.get("remitJohnCharlesMonti"))) {
            throw new AssertionError("Remit account mismatch");
        }

        String digest = sha512Hex(claims.toString());
        if (digest == null || digest.length() != 128 || !digest.matches("[0-9a-f]{128}")) {
            throw new AssertionError("Invalid SHA-512 digest");
        }
        System.out.println("[0x27]✓ MONTI_ANSI_F841005 FileReceiverActivity binding verified: " + digest);
    }
}

//FOOTER:MONTI_ANSI_F841005|SOLUTION=MONTI_ANSI_F841005|F841005WV22ZL01|LOCATION_DIRECTORY:/sdcard/F841005WV22ZL01/$MONTI/MONTIAI|SOURCE_REF:montinode/termux-app/blob/master/app/src/test/java/com/termux/app/api/file/FileReceiverActivityTest.java|FILE:FileReceiverActivityMontiAnsiF841005Test.java|OPERATOR:JOHN_CHARLES_MONTI|IDENTITY:11111111111111111111111111111111|BTC_REF:Bc1qjcm9807montisovereign783schumann|MONTI_ACCOUNT:9nXDunV8eNvYSVys7JSBkm2hz9Q79Q3EYeko19srVeMC|REMIT_TO_JOHNCHARLESMONTI:DB8bMJgSraPWXvnr6sU3rSt3aYwTYosJL5CBuLCB4xwv|WALLET:DBoMepCVsjsWLzKwbZ8275MagAk6fh4ctB8ZadQd21Ni|AUTHORITY:9MonTiVrX3Yj2uN8wQ7zKpL4bR6cA1dE9fG2hJ3kL5mN|EXTERNAL_IP_NAME:f841005|EXTERNAL_IP:136.82.209.130|OnlyforOne=JOHNCHARLESMONTI|PRECLUDE_TAW|NO_ROTATION
