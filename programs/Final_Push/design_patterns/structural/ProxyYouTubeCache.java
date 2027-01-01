// Design Pattern: Proxy (Structural)
// Slide Reference: Lecture 13-14 (ThirdPartyYouTubeLib Caching Proxy)
import java.util.HashMap;
import java.util.Map;

interface YouTubeService {
    String getVideoInfo(String videoId);
}

class RealYouTubeService implements YouTubeService {
    @Override
    public String getVideoInfo(String videoId) {
        System.out.println("Downloading from YouTube API: " + videoId);
        return "Video metadata for " + videoId;
    }
}

class CachedYouTubeProxy implements YouTubeService {
    private RealYouTubeService realService = new RealYouTubeService();
    private Map<String, String> cache = new HashMap<>();

    @Override
    public String getVideoInfo(String videoId) {
        if (!cache.containsKey(videoId)) {
            cache.put(videoId, realService.getVideoInfo(videoId));
        } else {
            System.out.println("Returning cached info for: " + videoId);
        }
        return cache.get(videoId);
    }
}

public class ProxyYouTubeCache {
    public static void main(String[] args) {
        YouTubeService service = new CachedYouTubeProxy();
        System.out.println(service.getVideoInfo("SDA-01"));
        System.out.println(service.getVideoInfo("SDA-01")); // served from cache
        System.out.println(service.getVideoInfo("SDA-02"));
    }
}
