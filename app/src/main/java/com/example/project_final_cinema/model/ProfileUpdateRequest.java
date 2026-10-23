package com.example.project_final_cinema.model;

import com.google.gson.TypeAdapter;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;

/**
 * DTO yêu cầu cập nhật hồ sơ người dùng gửi lên Supabase PostgREST qua PATCH.
 *
 * <p>Theo schema và chính sách RLS {@code profile_edit_self}:
 * Client authenticated chỉ được phép cập nhật các cột {@code (full_name, phone_e164, avatar_path)}.
 * Không được gửi {@code user_id}, {@code role}, {@code email} hoặc các trường phân quyền khác.
 *
 * <p>Đặc tả Serialization (P05):
 * <ul>
 *   <li>{@code full_name}: Luôn serialize nếu có giá trị.</li>
 *   <li>{@code phone_e164}: Luôn serialize kể cả khi {@code null} (thành {@code "phone_e164": null})
 *       để PostgREST cập nhật giá trị NULL vào cột {@code phone_e164} trên Supabase khi người dùng xóa số điện thoại.</li>
 *   <li>{@code avatar_path}: Chỉ serialize khi khác {@code null}. Không serialize khi {@code null}
 *       để tránh vô tình ghi đè / xóa mất ảnh đại diện hiện có của người dùng.</li>
 * </ul>
 */
@JsonAdapter(ProfileUpdateRequest.Adapter.class)
public final class ProfileUpdateRequest {
    @SerializedName("full_name")
    private final String fullName;

    @SerializedName("phone_e164")
    private final String phoneE164;

    @SerializedName("avatar_path")
    private final String avatarPath;

    public ProfileUpdateRequest(String fullName, String phoneE164, String avatarPath) {
        this.fullName = fullName;
        this.phoneE164 = phoneE164;
        this.avatarPath = avatarPath;
    }

    public static ProfileUpdateRequest of(String fullName, String phoneE164) {
        return new ProfileUpdateRequest(fullName, phoneE164, null);
    }

    public static ProfileUpdateRequest of(String fullName, String phoneE164, String avatarPath) {
        return new ProfileUpdateRequest(fullName, phoneE164, avatarPath);
    }

    public String getFullName() { return fullName; }
    public String getPhoneE164() { return phoneE164; }
    public String getAvatarPath() { return avatarPath; }

    public static final class Adapter extends TypeAdapter<ProfileUpdateRequest> {
        @Override
        public void write(JsonWriter out, ProfileUpdateRequest value) throws IOException {
            if (value == null) {
                out.nullValue();
                return;
            }
            boolean prevSerializeNulls = out.getSerializeNulls();
            try {
                out.beginObject();
                if (value.getFullName() != null) {
                    out.name("full_name").value(value.getFullName());
                }
                // P05: Explicitly serialize phone_e164: null when phoneE164 is null
                out.setSerializeNulls(true);
                out.name("phone_e164");
                if (value.getPhoneE164() != null) {
                    out.value(value.getPhoneE164());
                } else {
                    out.nullValue();
                }
                // Restore serializeNulls to false for avatar_path and any other optional fields
                out.setSerializeNulls(false);
                if (value.getAvatarPath() != null) {
                    out.name("avatar_path").value(value.getAvatarPath());
                }
                out.endObject();
            } finally {
                out.setSerializeNulls(prevSerializeNulls);
            }
        }

        @Override
        public ProfileUpdateRequest read(JsonReader in) throws IOException {
            if (in.peek() == JsonToken.NULL) {
                in.nextNull();
                return null;
            }
            String fullName = null;
            String phoneE164 = null;
            String avatarPath = null;
            in.beginObject();
            while (in.hasNext()) {
                String name = in.nextName();
                if (in.peek() == JsonToken.NULL) {
                    in.nextNull();
                    continue;
                }
                switch (name) {
                    case "full_name":
                        fullName = in.nextString();
                        break;
                    case "phone_e164":
                        phoneE164 = in.nextString();
                        break;
                    case "avatar_path":
                        avatarPath = in.nextString();
                        break;
                    default:
                        in.skipValue();
                        break;
                }
            }
            in.endObject();
            return new ProfileUpdateRequest(fullName, phoneE164, avatarPath);
        }
    }
}
