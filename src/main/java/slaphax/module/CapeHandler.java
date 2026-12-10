package slaphax.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import slaphax.main.Slaphax;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Resolves the cape texture for the current settings, falling back when a variant has no texture on disk.
 *
 * Vanilla loads textures with nearest-neighbour filtering and no mipmaps, which makes every cape look like blocky
 * pixel art however sharp the PNG is (and shimmer when it is minified). The cape textures are therefore read here
 * and uploaded with linear filtering plus a mipmap chain.
 */
public class CapeHandler {

    private static final String PLAIN = "slap";
    private static final String SIDEWAYS = "slap_side";
    private static CapeHandler instance;

    /** texture path -> filtered texture; a null value remembers a texture that failed to load. */
    private final Map<String, ResourceLocation> filtered = new HashMap<>();

    public static CapeHandler getInstance() {
        if (instance == null)
            instance = new CapeHandler();
        return instance;
    }

    public void init() {
    }

    public ResourceLocation getCapeLocation() {
        Cape cape = Slaphax.getSlaphax().getModuleManager().getModuleByClass(Cape.class);
        boolean sideways = cape != null && cape.sideways.getValue();
        boolean invert = cape != null && cape.invert.getValue();

        ResourceLocation chosen = location(sideways ? SIDEWAYS : PLAIN, invert);
        if (exists(chosen))
            return filtered(chosen);

        // a variant that is missing just means the plainer one
        ResourceLocation plainSame = location(sideways ? SIDEWAYS : PLAIN, false);
        if (exists(plainSame))
            return filtered(plainSame);
        if (sideways && exists(location(PLAIN, invert)))
            return filtered(location(PLAIN, invert));
        return filtered(location(PLAIN, false));
    }

    public boolean hasCape() {
        return true;
    }

    private static ResourceLocation location(String name, boolean invert) {
        return new ResourceLocation("slaphax", "cape/" + name + (invert ? "_inverted" : "") + ".png");
    }

    private static String resourcePath(ResourceLocation location) {
        return "/assets/" + location.getResourceDomain() + "/" + location.getResourcePath();
    }

    private static boolean exists(ResourceLocation location) {
        return CapeHandler.class.getResource(resourcePath(location)) != null;
    }

    /** The smoothly filtered copy of a cape texture; the plain resource location if it cannot be built. */
    private ResourceLocation filtered(ResourceLocation location) {
        String key = location.toString();
        if (filtered.containsKey(key)) {
            ResourceLocation ready = filtered.get(key);
            return ready != null ? ready : location;
        }
        ResourceLocation built = null;
        try (InputStream in = CapeHandler.class.getResourceAsStream(resourcePath(location))) {
            if (in != null) {
                BufferedImage image = ImageIO.read(in);
                if (image != null) {
                    DynamicTexture texture = new DynamicTexture(image);
                    smooth(texture.getGlTextureId());
                    built = Minecraft.getMinecraft().getTextureManager()
                            .getDynamicTextureLocation("slaphax_cape", texture);
                }
            }
        } catch (Exception | LinkageError e) {
            e.printStackTrace();
        }
        filtered.put(key, built);
        return built != null ? built : location;
    }

    /** Linear magnification, trilinear minification over a generated mipmap chain. */
    private static void smooth(int glTexture) {
        GlStateManager.bindTexture(glTexture);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        try {
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        } catch (Exception | LinkageError e) {
            // no mipmap support: plain linear still removes the blockiness
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        }
    }
}
