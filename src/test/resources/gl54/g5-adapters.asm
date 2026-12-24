acup.gunfeel.gl54.MagItem.use(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;
  var 25 2
  var 25 3
  call 182 net/minecraft/world/entity/player/Player.getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;
  var 58 4
  var 25 1
  call 182 net/minecraft/world/level/Level.isClientSide()Z
  IFEQ @9
  field 178 net/minecraft/world/InteractionResult.SUCCESS:Lnet/minecraft/world/InteractionResult$Success;
  ARETURN
  var 25 2
  INSTANCEOF net/minecraft/server/level/ServerPlayer
  IFEQ @16
  var 25 2
  CHECKCAST net/minecraft/server/level/ServerPlayer
  var 58 5
  GOTO @18
  field 178 net/minecraft/world/InteractionResult.PASS:Lnet/minecraft/world/InteractionResult$Pass;
  ARETURN
  var 25 2
  call 182 net/minecraft/world/entity/player/Player.isShiftKeyDown()Z
  IFEQ @35
  var 25 2
  call 182 net/minecraft/world/entity/player/Player.getInventory()Lnet/minecraft/world/entity/player/Inventory;
  var 25 4
  call 184 acup/gunfeel/gl54/MagUnload.use(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
  var 58 6
  var 25 6
  IFNULL @33
  field 178 net/minecraft/world/InteractionResult.SUCCESS:Lnet/minecraft/world/InteractionResult$Success;
  var 25 6
  CHECKCAST net/minecraft/world/item/ItemStack
  call 182 net/minecraft/world/InteractionResult$Success.heldItemTransformedTo(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/InteractionResult$Success;
  ARETURN
  field 178 net/minecraft/world/InteractionResult.SUCCESS:Lnet/minecraft/world/InteractionResult$Success;
  ARETURN
  var 25 3
  field 178 net/minecraft/world/InteractionHand.MAIN_HAND:Lnet/minecraft/world/InteractionHand;
  IF_ACMPNE @42
  var 25 2
  call 182 net/minecraft/world/entity/player/Player.getInventory()Lnet/minecraft/world/entity/player/Inventory;
  call 182 net/minecraft/world/entity/player/Inventory.getSelectedSlot()I
  GOTO @43
  BIPUSH 40
  var 54 6
  field 178 acup/gunfeel/gl54/MagStacks.OPS:Lacup/gunfeel/gl54/MagSession$Ops;
  var 25 2
  call 182 net/minecraft/world/entity/player/Player.getInventory()Lnet/minecraft/world/entity/player/Inventory;
  call 184 acup/gunfeel/gl54/MagStacks.slots(Lnet/minecraft/world/entity/player/Inventory;)Lacup/gunfeel/gl54/MagSession$Slots;
  var 21 6
  call 184 acup/gunfeel/gl54/MagSession.open(Lacup/gunfeel/gl54/MagSession$Ops;Lacup/gunfeel/gl54/MagSession$Slots;I)Lacup/gunfeel/gl54/MagSession;
  var 58 7
  var 25 7
  IFNONNULL @59
  var 25 5
  ldc message.ntmgunfeel.gl54_mag_no_room
  call 184 net/minecraft/network/chat/Component.translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;
  call 182 net/minecraft/server/level/ServerPlayer.sendOverlayMessage(Lnet/minecraft/network/chat/Component;)V
  field 178 net/minecraft/world/InteractionResult.SUCCESS:Lnet/minecraft/world/InteractionResult$Success;
  ARETURN
  var 25 5
  NEW net/minecraft/world/SimpleMenuProvider
  DUP
  var 25 7
  indy createMenu [(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;, acup/gunfeel/gl54/MagItem.lambda$use$0(Lacup/gunfeel/gl54/MagSession;ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu; (6), (ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/inventory/AbstractContainerMenu;]
  ldc item.ntmgunfeel.gl54_mag.window
  call 184 net/minecraft/network/chat/Component.translatable(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;
  call 183 net/minecraft/world/SimpleMenuProvider.<init>(Lnet/minecraft/world/inventory/MenuConstructor;Lnet/minecraft/network/chat/Component;)V
  call 182 net/minecraft/server/level/ServerPlayer.openMenu(Lnet/minecraft/world/MenuProvider;)Ljava/util/OptionalInt;
  POP
  field 178 net/minecraft/world/InteractionResult.SUCCESS:Lnet/minecraft/world/InteractionResult$Success;
  ARETURN
acup.gunfeel.gl54.MagItem.give(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)V
  var 25 0
  call 182 net/minecraft/world/entity/player/Player.getInventory()Lnet/minecraft/world/entity/player/Inventory;
  var 25 1
  call 184 acup/gunfeel/gl54/MagUnload.give(Ljava/lang/Object;Ljava/lang/Object;)V
  RETURN
acup.gunfeel.gl54.PressLoading.perform(ILjava/util/List;Lnet/minecraft/world/Container;)Ljava/util/List;
  var 21 0
  var 25 1
  var 25 2
  call 184 acup/gunfeel/gl54/PressWork.perform(ILjava/util/List;Ljava/lang/Object;)Ljava/util/List;
  ARETURN
acup.gunfeel.gl54.MagMenu.quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.window:Lacup/gunfeel/gl54/MagClicks$Window;
  var 21 2
  call 184 acup/gunfeel/gl54/MagClicks.quickMove(Lacup/gunfeel/gl54/MagClicks$Window;I)V
  field 178 net/minecraft/world/item/ItemStack.EMPTY:Lnet/minecraft/world/item/ItemStack;
  ARETURN
acup.gunfeel.gl54.MagMenu.clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V
  var 25 3
  field 178 net/minecraft/world/inventory/ContainerInput.SWAP:Lnet/minecraft/world/inventory/ContainerInput;
  IF_ACMPNE @5
  ICONST_1
  GOTO @6
  ICONST_0
  var 25 3
  field 178 net/minecraft/world/inventory/ContainerInput.SWAP:Lnet/minecraft/world/inventory/ContainerInput;
  IF_ACMPNE @17
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.locked:Lnet/minecraft/world/inventory/DataSlot;
  call 182 net/minecraft/world/inventory/DataSlot.get()I
  IFLE @17
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.locked:Lnet/minecraft/world/inventory/DataSlot;
  call 182 net/minecraft/world/inventory/DataSlot.get()I
  GOTO @18
  ICONST_0
  var 21 2
  call 184 acup/gunfeel/gl54/MagClicks.refused(ZII)Z
  IFEQ @22
  RETURN
  var 25 0
  ICONST_1
  field 181 acup/gunfeel/gl54/MagMenu.clicking:Z
  var 25 0
  var 21 1
  var 21 2
  var 25 3
  var 25 4
  call 183 net/minecraft/world/inventory/AbstractContainerMenu.clicked(IILnet/minecraft/world/inventory/ContainerInput;Lnet/minecraft/world/entity/player/Player;)V
  var 25 0
  ICONST_0
  field 181 acup/gunfeel/gl54/MagMenu.clicking:Z
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.changed:Z
  IFEQ @55
  var 25 0
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu.remaining()Ljava/util/List;
  call 182 acup/gunfeel/gl54/MagMenu.setCells(Ljava/util/List;)V
  GOTO @55
  var 58 5
  var 25 0
  ICONST_0
  field 181 acup/gunfeel/gl54/MagMenu.clicking:Z
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.changed:Z
  IFEQ @53
  var 25 0
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu.remaining()Ljava/util/List;
  call 182 acup/gunfeel/gl54/MagMenu.setCells(Ljava/util/List;)V
  var 25 5
  ATHROW
  RETURN
acup.gunfeel.gl54.MagMenu.slotsChanged(Lnet/minecraft/world/Container;)V
  var 25 1
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.cells:Lnet/minecraft/world/SimpleContainer;
  IF_ACMPEQ @8
  var 25 0
  var 25 1
  call 183 net/minecraft/world/inventory/AbstractContainerMenu.slotsChanged(Lnet/minecraft/world/Container;)V
  GOTO @26
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.fixing:Z
  IFEQ @12
  RETURN
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.clicking:Z
  IFEQ @19
  var 25 0
  ICONST_1
  field 181 acup/gunfeel/gl54/MagMenu.changed:Z
  GOTO @26
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.session:Lacup/gunfeel/gl54/MagSession;
  IFNULL @26
  var 25 0
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu.remaining()Ljava/util/List;
  call 182 acup/gunfeel/gl54/MagMenu.setCells(Ljava/util/List;)V
  RETURN
acup.gunfeel.gl54.MagMenu.setCells(Ljava/util/List;)V
  var 25 0
  ICONST_0
  field 181 acup/gunfeel/gl54/MagMenu.changed:Z
  var 25 0
  ICONST_1
  field 181 acup/gunfeel/gl54/MagMenu.fixing:Z
  var 25 1
  call 184 acup/gunfeel/gl54/MagWindow.cells(Ljava/util/List;)Ljava/util/List;
  var 58 2
  ICONST_0
  var 54 3
  var 21 3
  BIPUSH 8
  IF_ICMPGE @33
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.cells:Lnet/minecraft/world/SimpleContainer;
  var 21 3
  var 25 2
  var 21 3
  call 185 java/util/List.get(I)Ljava/lang/Object;
  CHECKCAST java/lang/String
  call 182 java/lang/String.isEmpty()Z
  IFEQ @25
  field 178 net/minecraft/world/item/ItemStack.EMPTY:Lnet/minecraft/world/item/ItemStack;
  GOTO @30
  var 25 2
  var 21 3
  call 185 java/util/List.get(I)Ljava/lang/Object;
  CHECKCAST java/lang/String
  call 184 acup/gunfeel/gl54/MagMenu.grenade(Ljava/lang/String;)Lnet/minecraft/world/item/ItemStack;
  call 182 net/minecraft/world/SimpleContainer.setItem(ILnet/minecraft/world/item/ItemStack;)V
  IINC 3 1
  GOTO @11
  var 25 0
  ICONST_0
  field 181 acup/gunfeel/gl54/MagMenu.fixing:Z
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.session:Lacup/gunfeel/gl54/MagSession;
  IFNULL @46
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu.session:Lacup/gunfeel/gl54/MagSession;
  var 25 1
  call 182 acup/gunfeel/gl54/MagSession.write(Ljava/util/List;)Z
  POP
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu.broadcastChanges()V
  RETURN
acup.gunfeel.gl54.MagMenu.key(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;
  var 25 0
  call 182 net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;
  var 58 2
  var 25 2
  INSTANCEOF acup/gunfeel/gl54/GrenadeItem
  IFEQ @12
  var 25 2
  CHECKCAST acup/gunfeel/gl54/GrenadeItem
  var 58 1
  var 25 1
  field 180 acup/gunfeel/gl54/GrenadeItem.kind:Ljava/lang/String;
  GOTO @13
  ldc
  ARETURN
acup.gunfeel.gl54.MagMenu.access$000(Lacup/gunfeel/gl54/MagMenu;Lnet/minecraft/world/item/ItemStack;IIZ)Z
  var 25 0
  var 25 1
  var 21 2
  var 21 3
  var 21 4
  call 182 acup/gunfeel/gl54/MagMenu.moveItemStackTo(Lnet/minecraft/world/item/ItemStack;IIZ)Z
  IRETURN
acup.gunfeel.gl54.MagMenu$1.slot(I)Ljava/lang/Object;
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$1.this$0:Lacup/gunfeel/gl54/MagMenu;
  field 180 acup/gunfeel/gl54/MagMenu.slots:Lnet/minecraft/core/NonNullList;
  var 21 1
  call 182 net/minecraft/core/NonNullList.get(I)Ljava/lang/Object;
  ARETURN
acup.gunfeel.gl54.MagMenu$1.containerSlot(Ljava/lang/Object;)I
  var 25 1
  CHECKCAST net/minecraft/world/inventory/Slot
  call 182 net/minecraft/world/inventory/Slot.getContainerSlot()I
  IRETURN
acup.gunfeel.gl54.MagMenu$1.locked()I
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$1.this$0:Lacup/gunfeel/gl54/MagMenu;
  field 180 acup/gunfeel/gl54/MagMenu.locked:Lnet/minecraft/world/inventory/DataSlot;
  call 182 net/minecraft/world/inventory/DataSlot.get()I
  IRETURN
acup.gunfeel.gl54.MagMenu$1.hasItem(Ljava/lang/Object;)Z
  var 25 1
  CHECKCAST net/minecraft/world/inventory/Slot
  call 182 net/minecraft/world/inventory/Slot.hasItem()Z
  IRETURN
acup.gunfeel.gl54.MagMenu$1.item(Ljava/lang/Object;)Ljava/lang/Object;
  var 25 1
  CHECKCAST net/minecraft/world/inventory/Slot
  call 182 net/minecraft/world/inventory/Slot.getItem()Lnet/minecraft/world/item/ItemStack;
  ARETURN
acup.gunfeel.gl54.MagMenu$1.one(Ljava/lang/Object;)Ljava/lang/Object;
  var 25 1
  CHECKCAST net/minecraft/world/inventory/Slot
  call 182 net/minecraft/world/inventory/Slot.getItem()Lnet/minecraft/world/item/ItemStack;
  ICONST_1
  call 182 net/minecraft/world/item/ItemStack.copyWithCount(I)Lnet/minecraft/world/item/ItemStack;
  ARETURN
acup.gunfeel.gl54.MagMenu$1.moveOut(Ljava/lang/Object;)V
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$1.this$0:Lacup/gunfeel/gl54/MagMenu;
  var 25 1
  CHECKCAST net/minecraft/world/item/ItemStack
  BIPUSH 8
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$1.this$0:Lacup/gunfeel/gl54/MagMenu;
  field 180 acup/gunfeel/gl54/MagMenu.slots:Lnet/minecraft/core/NonNullList;
  call 182 net/minecraft/core/NonNullList.size()I
  ICONST_1
  call 184 acup/gunfeel/gl54/MagMenu.access$000(Lacup/gunfeel/gl54/MagMenu;Lnet/minecraft/world/item/ItemStack;IIZ)Z
  POP
  RETURN
acup.gunfeel.gl54.MagMenu$1.isEmpty(Ljava/lang/Object;)Z
  var 25 1
  CHECKCAST net/minecraft/world/item/ItemStack
  call 182 net/minecraft/world/item/ItemStack.isEmpty()Z
  IRETURN
acup.gunfeel.gl54.MagMenu$1.shrink(Ljava/lang/Object;)V
  var 25 1
  CHECKCAST net/minecraft/world/item/ItemStack
  ICONST_1
  call 182 net/minecraft/world/item/ItemStack.shrink(I)V
  RETURN
acup.gunfeel.gl54.MagMenu$1.changed(Ljava/lang/Object;)V
  var 25 1
  CHECKCAST net/minecraft/world/inventory/Slot
  call 182 net/minecraft/world/inventory/Slot.setChanged()V
  RETURN
acup.gunfeel.gl54.MagMenu$1.key(Ljava/lang/Object;)Ljava/lang/String;
  var 25 1
  CHECKCAST net/minecraft/world/item/ItemStack
  call 184 acup/gunfeel/gl54/MagMenu.key(Lnet/minecraft/world/item/ItemStack;)Ljava/lang/String;
  ARETURN
acup.gunfeel.gl54.MagMenu$1.remaining()Ljava/util/List;
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$1.this$0:Lacup/gunfeel/gl54/MagMenu;
  call 182 acup/gunfeel/gl54/MagMenu.remaining()Ljava/util/List;
  ARETURN
acup.gunfeel.gl54.MagMenu$1.setCells(Ljava/util/List;)V
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$1.this$0:Lacup/gunfeel/gl54/MagMenu;
  var 25 1
  call 182 acup/gunfeel/gl54/MagMenu.setCells(Ljava/util/List;)V
  RETURN
acup.gunfeel.gl54.MagMenu$Held.mayPlace(Lnet/minecraft/world/item/ItemStack;)Z
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu$Held.getContainerSlot()I
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$Held.this$0:Lacup/gunfeel/gl54/MagMenu;
  field 180 acup/gunfeel/gl54/MagMenu.locked:Lnet/minecraft/world/inventory/DataSlot;
  call 182 net/minecraft/world/inventory/DataSlot.get()I
  call 184 acup/gunfeel/gl54/MagClicks.open(II)Z
  IFEQ @14
  var 25 0
  var 25 1
  call 183 net/minecraft/world/inventory/Slot.mayPlace(Lnet/minecraft/world/item/ItemStack;)Z
  IFEQ @14
  ICONST_1
  GOTO @15
  ICONST_0
  IRETURN
acup.gunfeel.gl54.MagMenu$Held.mayPickup(Lnet/minecraft/world/entity/player/Player;)Z
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu$Held.getContainerSlot()I
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$Held.this$0:Lacup/gunfeel/gl54/MagMenu;
  field 180 acup/gunfeel/gl54/MagMenu.locked:Lnet/minecraft/world/inventory/DataSlot;
  call 182 net/minecraft/world/inventory/DataSlot.get()I
  call 184 acup/gunfeel/gl54/MagClicks.open(II)Z
  IFEQ @14
  var 25 0
  var 25 1
  call 183 net/minecraft/world/inventory/Slot.mayPickup(Lnet/minecraft/world/entity/player/Player;)Z
  IFEQ @14
  ICONST_1
  GOTO @15
  ICONST_0
  IRETURN
acup.gunfeel.gl54.MagMenu$Cell.mayPlace(Lnet/minecraft/world/item/ItemStack;)Z
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu$Cell.hasItem()Z
  var 54 2
  var 21 2
  var 21 2
  IFNE @12
  var 25 1
  call 182 net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;
  INSTANCEOF acup/gunfeel/gl54/GrenadeItem
  IFEQ @12
  ICONST_1
  GOTO @13
  ICONST_0
  call 184 acup/gunfeel/gl54/MagClicks.cellPlace(ZZ)Z
  IRETURN
acup.gunfeel.gl54.MagMenu$Cell.mayPickup(Lnet/minecraft/world/entity/player/Player;)Z
  var 25 0
  call 182 acup/gunfeel/gl54/MagMenu$Cell.getContainerSlot()I
  var 25 0
  field 180 acup/gunfeel/gl54/MagMenu$Cell.this$0:Lacup/gunfeel/gl54/MagMenu;
  call 182 acup/gunfeel/gl54/MagMenu.remaining()Ljava/util/List;
  call 184 acup/gunfeel/gl54/MagClicks.cellPickup(ILjava/util/List;)Z
  IRETURN
acup.gunfeel.gl54.MagMenu$Cell.getMaxStackSize()I
  ICONST_1
  IRETURN
acup.gunfeel.mixin.MixinAmmoPress.gunfeel$store(Ljava/util/List;)V
  var 25 1
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  call 185 java/util/List.equals(Ljava/lang/Object;)Z
  IFEQ @6
  RETURN
  var 25 0
  call 182 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$selected()Ljava/util/List;
  var 58 2
  var 25 0
  var 25 1
  field 181 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  var 25 2
  IFNULL @20
  var 25 0
  var 25 1
  var 25 2
  indy getAsInt [()I, acup/gunfeel/gl54/PressSync.recipes()I (6), ()I]
  call 184 acup/gunfeel/gl54/PressRules.follow(Ljava/util/List;Ljava/util/List;Ljava/util/function/IntSupplier;)I
  call 182 acup/gunfeel/mixin/MixinAmmoPress.hbm$syncSet$BlockEntityMachineAmmoPress$selectedRecipe(I)V
  var 25 0
  CHECKCAST net/minecraft/world/level/block/entity/BlockEntity
  call 182 net/minecraft/world/level/block/entity/BlockEntity.setChanged()V
  var 25 0
  CHECKCAST com/hbm/blockentity/machine/BlockEntityMachineAmmoPress
  call 184 acup/gunfeel/gl54/PressSync.broadcast(Lcom/hbm/blockentity/machine/BlockEntityMachineAmmoPress;)V
  RETURN
acup.gunfeel.mixin.MixinAmmoPress.gunfeel$place(ILnet/minecraft/world/item/ItemStack;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable;)V
  var 25 0
  call 182 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$selected()Ljava/util/List;
  var 58 4
  var 25 2
  call 182 net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;
  field 178 acup/gunfeel/gl54/Gl54Items.MAG_EMPTY:Lcom/hbm/registration/RegistryHandle;
  call 185 com/hbm/registration/RegistryHandle.get()Ljava/lang/Object;
  IF_ACMPNE @10
  ICONST_1
  GOTO @11
  ICONST_0
  var 54 5
  var 25 2
  call 182 net/minecraft/world/item/ItemStack.getItem()Lnet/minecraft/world/item/Item;
  var 58 8
  var 25 8
  INSTANCEOF acup/gunfeel/gl54/GrenadeItem
  IFEQ @24
  var 25 8
  CHECKCAST acup/gunfeel/gl54/GrenadeItem
  var 58 7
  var 25 7
  field 180 acup/gunfeel/gl54/GrenadeItem.kind:Ljava/lang/String;
  GOTO @25
  ACONST_NULL
  var 58 6
  var 25 4
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPress.selectedRecipe:I
  var 21 1
  var 25 6
  var 21 5
  call 184 acup/gunfeel/gl54/PressRules.place(Ljava/util/List;IILjava/lang/String;Z)I
  var 54 7
  var 21 7
  ICONST_M1
  IF_ICMPEQ @46
  var 25 3
  var 21 7
  ICONST_1
  IF_ICMPNE @43
  ICONST_1
  GOTO @44
  ICONST_0
  call 184 java/lang/Boolean.valueOf(Z)Ljava/lang/Boolean;
  call 182 org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable.setReturnValue(Ljava/lang/Object;)V
  RETURN
acup.gunfeel.mixin.MixinAmmoPress.gunfeel$control(Lnet/minecraft/nbt/CompoundTag;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V
  var 25 1
  ldc gunfeelForget
  call 182 net/minecraft/nbt/CompoundTag.contains(Ljava/lang/String;)Z
  IFEQ @16
  var 25 0
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  var 25 1
  ldc gunfeelForget
  ICONST_M1
  call 182 net/minecraft/nbt/CompoundTag.getIntOr(Ljava/lang/String;I)I
  call 184 acup/gunfeel/gl54/PressLayouts.forget(Ljava/util/List;I)Ljava/util/List;
  call 182 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$store(Ljava/util/List;)V
  var 25 2
  call 182 org/spongepowered/asm/mixin/injection/callback/CallbackInfo.cancel()V
  GOTO @28
  var 25 1
  ldc selection
  ICONST_M1
  call 182 net/minecraft/nbt/CompoundTag.getIntOr(Ljava/lang/String;I)I
  call 184 acup/gunfeel/gl54/PressSync.recipes()I
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  call 185 java/util/List.size()I
  call 184 acup/gunfeel/gl54/PressRules.past(III)Z
  IFEQ @28
  var 25 2
  call 182 org/spongepowered/asm/mixin/injection/callback/CallbackInfo.cancel()V
  RETURN
acup.gunfeel.mixin.MixinAmmoPress.gunfeel$load(Lnet/minecraft/world/level/storage/ValueInput;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V
  var 25 0
  var 25 1
  ldc gunfeel_layouts
  field 178 acup/gunfeel/gl54/PressLayouts.CODEC:Lcom/mojang/serialization/Codec;
  call 185 net/minecraft/world/level/storage/ValueInput.read(Ljava/lang/String;Lcom/mojang/serialization/Codec;)Ljava/util/Optional;
  call 184 java/util/List.of()Ljava/util/List;
  call 182 java/util/Optional.orElse(Ljava/lang/Object;)Ljava/lang/Object;
  CHECKCAST java/util/Collection
  call 184 java/util/List.copyOf(Ljava/util/Collection;)Ljava/util/List;
  field 181 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  RETURN
acup.gunfeel.mixin.MixinAmmoPress.gunfeel$save(Lnet/minecraft/world/level/storage/ValueOutput;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  call 185 java/util/List.isEmpty()Z
  IFNE @10
  var 25 1
  ldc gunfeel_layouts
  field 178 acup/gunfeel/gl54/PressLayouts.CODEC:Lcom/mojang/serialization/Codec;
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPress.gunfeel$layouts:Ljava/util/List;
  call 185 net/minecraft/world/level/storage/ValueOutput.store(Ljava/lang/String;Lcom/mojang/serialization/Codec;Ljava/lang/Object;)V
  RETURN
acup.gunfeel.mixin.MixinAmmoPressScreen.gunfeel$search(Ljava/lang/String;Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V
  var 25 0
  call 182 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$self()Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;
  call 182 net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.getMenu()Lnet/minecraft/world/inventory/AbstractContainerMenu;
  CHECKCAST com/hbm/inventory/container/MenuMachineAmmoPress
  call 182 com/hbm/inventory/container/MenuMachineAmmoPress.blockEntity()Lnet/minecraft/world/level/block/entity/BlockEntity;
  CHECKCAST com/hbm/blockentity/machine/BlockEntityMachineAmmoPress
  var 58 3
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$extras:Lacup/gunfeel/gl54/PressScreenExtras;
  var 25 3
  var 25 1
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.recipes:Ljava/util/List;
  call 185 java/util/List.size()I
  call 182 acup/gunfeel/gl54/PressScreenExtras.search(Lcom/hbm/blockentity/machine/BlockEntityMachineAmmoPress;Ljava/lang/String;I)V
  var 25 0
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.recipes:Ljava/util/List;
  call 185 java/util/List.size()I
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$extras:Lacup/gunfeel/gl54/PressScreenExtras;
  call 182 acup/gunfeel/gl54/PressScreenExtras.shown()I
  call 184 acup/gunfeel/gl54/PressSelector.pages(II)I
  field 181 acup/gunfeel/mixin/MixinAmmoPressScreen.size:I
  RETURN
acup.gunfeel.mixin.MixinAmmoPressScreen.gunfeel$refresh(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIFLorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V
  var 25 0
  call 182 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$self()Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;
  call 182 net/minecraft/client/gui/screens/inventory/AbstractContainerScreen.getMenu()Lnet/minecraft/world/inventory/AbstractContainerMenu;
  CHECKCAST com/hbm/inventory/container/MenuMachineAmmoPress
  call 182 com/hbm/inventory/container/MenuMachineAmmoPress.blockEntity()Lnet/minecraft/world/level/block/entity/BlockEntity;
  CHECKCAST com/hbm/blockentity/machine/BlockEntityMachineAmmoPress
  var 58 6
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$extras:Lacup/gunfeel/gl54/PressScreenExtras;
  var 25 6
  call 182 acup/gunfeel/gl54/PressScreenExtras.changed(Lcom/hbm/blockentity/machine/BlockEntityMachineAmmoPress;)Z
  IFEQ @47
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$extras:Lacup/gunfeel/gl54/PressScreenExtras;
  var 25 6
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.search:Lnet/minecraft/client/gui/components/EditBox;
  IFNONNULL @20
  ldc
  GOTO @23
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.search:Lnet/minecraft/client/gui/components/EditBox;
  call 182 net/minecraft/client/gui/components/EditBox.getValue()Ljava/lang/String;
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.recipes:Ljava/util/List;
  call 185 java/util/List.size()I
  call 182 acup/gunfeel/gl54/PressScreenExtras.search(Lcom/hbm/blockentity/machine/BlockEntityMachineAmmoPress;Ljava/lang/String;I)V
  var 25 0
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.recipes:Ljava/util/List;
  call 185 java/util/List.size()I
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.gunfeel$extras:Lacup/gunfeel/gl54/PressScreenExtras;
  call 182 acup/gunfeel/gl54/PressScreenExtras.shown()I
  call 184 acup/gunfeel/gl54/PressSelector.pages(II)I
  field 181 acup/gunfeel/mixin/MixinAmmoPressScreen.size:I
  var 25 0
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.index:I
  var 25 0
  field 180 acup/gunfeel/mixin/MixinAmmoPressScreen.size:I
  call 184 java/lang/Math.min(II)I
  field 181 acup/gunfeel/mixin/MixinAmmoPressScreen.index:I
  var 25 0
  var 25 6
  field 180 com/hbm/blockentity/machine/BlockEntityMachineAmmoPress.selectedRecipe:I
  field 181 acup/gunfeel/mixin/MixinAmmoPressScreen.selection:I
  RETURN
