package android.net;

import android.os.Parcel;
import java.util.Collections;
import java.util.List;

public final class TestUri extends Uri {
    private final String raw;
    private TestUri(String raw) { this.raw = raw == null ? "" : raw; }
    public static Uri of(String value) { return new TestUri(value); }
    public static Uri empty() { return new TestUri(""); }
    @Override public boolean isHierarchical() { return true; }
    @Override public boolean isRelative() { return false; }
    @Override public String getScheme() { return "content"; }
    @Override public String getSchemeSpecificPart() { return raw; }
    @Override public String getEncodedSchemeSpecificPart() { return raw; }
    @Override public String getAuthority() { return ""; }
    @Override public String getEncodedAuthority() { return ""; }
    @Override public String getUserInfo() { return null; }
    @Override public String getEncodedUserInfo() { return null; }
    @Override public String getHost() { return null; }
    @Override public int getPort() { return -1; }
    @Override public String getPath() { return raw; }
    @Override public String getEncodedPath() { return raw; }
    @Override public String getQuery() { return null; }
    @Override public String getEncodedQuery() { return null; }
    @Override public String getFragment() { return null; }
    @Override public String getEncodedFragment() { return null; }
    @Override public List<String> getPathSegments() { return Collections.emptyList(); }
    @Override public String getLastPathSegment() { return raw; }
    @Override public String toString() { return raw; }
    @Override public Builder buildUpon() { throw new UnsupportedOperationException(); }
    @Override public int describeContents() { return 0; }
    @Override public void writeToParcel(Parcel dest, int flags) {}
}
