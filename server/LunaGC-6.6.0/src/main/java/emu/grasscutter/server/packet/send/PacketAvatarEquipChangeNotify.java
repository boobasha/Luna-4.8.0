package emu.grasscutter.server.packet.send;

import emu.grasscutter.game.avatar.Avatar;
import emu.grasscutter.game.inventory.*;
import emu.grasscutter.net.packet.*;
import emu.grasscutter.utils.Native48Wire;

public class PacketAvatarEquipChangeNotify extends BasePacket {

    public PacketAvatarEquipChangeNotify(Avatar avatar, GameItem item) {
        super(PacketOpcodes.AvatarEquipChangeNotify);

        byte[] weapon = null;
        byte[] reliquary = null;
        if (item.getItemData().getEquipType() == EquipType.EQUIP_WEAPON) {
            weapon = item.createSceneWeaponInfo().toByteArray();
        } else {
            reliquary = item.createSceneReliquaryInfo().toByteArray();
        }
        this.setData(
                Native48Wire.avatarEquipChange(
                        avatar.getGuid(),
                        item.getEquipSlot(),
                        item.getItemId(),
                        item.getGuid(),
                        weapon,
                        reliquary));
    }

    public PacketAvatarEquipChangeNotify(Avatar avatar, EquipType slot) {
        super(PacketOpcodes.AvatarEquipChangeNotify);

        this.setData(
                Native48Wire.avatarEquipChange(
                        avatar.getGuid(), slot.getValue(), 0, 0, null, null));
    }
}
