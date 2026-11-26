package com.example.android.notepad;

final class Live2DModels {
    private static final String[] IDS = {
            "Wanko", "Mark", "Hiyori", "Epsilon", "Chitose", "Tororo", "Hijiki"
    };

    private Live2DModels() { }

    static int indexOf(String id) {
        for (int index = 0; index < IDS.length; index++) {
            if (IDS[index].equals(id)) return index;
        }
        return 0;
    }

    static String idAt(int index) {
        return index >= 0 && index < IDS.length ? IDS[index] : IDS[0];
    }

    static String supported(String id) {
        return indexOf(id) == 0 && !IDS[0].equals(id) ? IDS[0] : id;
    }
}
