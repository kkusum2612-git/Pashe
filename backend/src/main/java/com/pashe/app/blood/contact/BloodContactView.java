package com.pashe.app.blood.contact;

import java.util.List;

/** Only the contact fields authorized for this viewer; never an entire account or donor profile. */
public record BloodContactView(boolean sharingEnabled, boolean canShare, List<Peer> contacts) {
    public record Peer(String name, String phone, boolean confirmed) {}
}
