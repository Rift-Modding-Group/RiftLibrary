package anightdazingzoroark.riftlib.jsonParsing.raw.geo;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

public class RawGeoModel {
    @SerializedName("riftlibrary:geometry")
    public List<MinecraftGeometry> geometry = List.of();

    public static class MinecraftGeometry {
        @SerializedName("description")
        public RawModelDescription description = new RawModelDescription(); //so that it may never start out as null

        @SerializedName("bones")
        public List<RawModelBone> bones = List.of(); //same here
    }

    public static class RawModelDescription {
        @SerializedName("identifier")
        public String identifier;

        @SerializedName("texture_width")
        public Integer texture_width;

        @SerializedName("texture_height")
        public Integer texture_height;

        @SerializedName("visible_bounds_width")
        public Double visible_bounds_width;

        @SerializedName("visible_bounds_height")
        public Double visible_bounds_height;

        @SerializedName("visible_bounds_offset")
        public double[] visible_bounds_offset;
    }

    public static class RawModelBone {
        @SerializedName("name")
        public String name;

        @SerializedName("parent")
        public String parent;

        @SerializedName("tags")
        public String[] tags = {};

        @SerializedName("pivot")
        public double[] pivot = new double[]{0, 0, 0};

        @SerializedName("rotation")
        public double[] rotation = new double[]{0, 0, 0};

        @SerializedName("inflate")
        public Double inflate;

        @SerializedName("mirror")
        public Boolean mirror;

        @SerializedName("cubes")
        public List<RawModelCube> cubes;

        @SerializedName("locators")
        public RawModelLocatorList locators;

        @SerializedName("bounding_boxes")
        public RawModelBoundingBoxList boundingBoxes;
    }

    public static class RawModelCube {
        @SerializedName("origin")
        public double[] origin = new double[]{};

        @SerializedName("pivot")
        public double[] pivot = new double[]{0, 0, 0};

        @SerializedName("rotation")
        public double[] rotation = new double[]{0, 0, 0};

        @SerializedName("size")
        public double[] size = new double[]{0, 0, 0};

        @SerializedName("inflate")
        public Double inflate;

        @SerializedName("mirror")
        public Boolean mirror;

        @SerializedName("uv")
        public RawUVUnion uv;
    }
}
