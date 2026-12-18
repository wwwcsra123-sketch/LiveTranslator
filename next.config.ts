import type { NextConfig } from "next";
const config: NextConfig = {
  devIndicators: false,
  async headers() {
    return [
      {
        source: "/LiveTranslate.apk",
        headers: [
          {
            key: "Content-Disposition",
            value: 'attachment; filename="LiveTranslate.apk"',
          },
          {
            key: "Content-Type",
            value: "application/vnd.android.package-archive",
          },
        ],
      },
    ];
  },
};
export default config;
