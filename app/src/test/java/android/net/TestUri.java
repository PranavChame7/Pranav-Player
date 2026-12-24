package android.net;

import android.os.Parcel;
import java.util.Collections;
import java.util.List;

/** Minimal concrete android.net.Uri stub for local JVM unit tests where Uri.EMPTY is null. */
public final class TestUri extends Uri {
    public static final Uri EMPTY_INSTANCE = new TestUri();

    public TestUri() {
        super();
    }

    @Override public Builder buildUpon() { return new Builder(); }
    @Override public String getAuthority() { return null; }
    @Override public String getEncodedAuthority() { return null; }
    @Override public String getEncodedFragment() { return null; }
    @Override public String getEncodedPath() { return ""; }
    @Override public String getEncodedQuery() { return null; }
    @Override public String getEncodedSchemeSpecificPart() { return ""; }
    @Override public String getEncodedUserInfo() { return null; }
    @Override public String getFragment() { return null; }
    @Override public String getHost() { return null; }
    @Override public String getLastPathSegment() { return null; }
    @Override public String getPath() { return ""; }
    @Override public List<String> getPathSegments() { return Collections.emptyList(); }
    @Override public int getPort() { return -1; }
    @Override public String getQuery() { return null; }
    @Override public String getScheme() { return null; }
    @Override public String getSchemeSpecificPart() { return ""; }
    @Override public String getUserInfo() { return null; }
    @Override public boolean isHierarchical() { return true; }
    @Override public boolean isRelative() { return true; }
    @Override public String toString() { return ""; }
    @Override public int describeContents() { return 0; }
    @Override public void writeToParcel(Parcel dest, int flags) {}
}
