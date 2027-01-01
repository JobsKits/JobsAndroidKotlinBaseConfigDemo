package com.jobs.androidkotlin.demos

public object DemoRoutes {
    val implemented: Set<String> get() = DatabaseLabs.IDS + TimerLabs.IDS + ControlLabs.IDS +
        BusinessLabs.IDS + NetworkLabs.IDS + ExtraLabs.IDS + EngineBridgeLab.IDS + ContainerLabs.IDS + PlatformLabs.IDS + InteractionLabs.IDS +
        ContactIndexLab.ID + HomeLinkageLab.IDS + MediaGridLab.IDS + MobileDatabaseLab.ID + JobsRemoteKitsLab.ID

    fun render(id: String, panel: DemoPanel): Boolean {
        when (id) {
            in MediaGridLab.IDS -> MediaGridLab.render(panel, id)
            JobsRemoteKitsLab.ID -> JobsRemoteKitsLab.render(panel)
            MobileDatabaseLab.ID -> MobileDatabaseLab(panel).render()
            in DatabaseLabs.IDS -> DatabaseLabs.render(panel, id)
            in TimerLabs.IDS -> TimerLabs.render(panel, id)
            in ControlLabs.IDS -> ControlLabs.render(panel, id)
            in BusinessLabs.IDS -> BusinessLabs.render(panel, id)
            in NetworkLabs.IDS -> NetworkLabs.render(panel, id)
            in ExtraLabs.IDS -> ExtraLabs.render(panel, id)
            in ContainerLabs.IDS -> ContainerLabs.render(panel, id)
            in EngineBridgeLab.IDS -> EngineBridgeLab.render(panel, id)
            in PlatformLabs.IDS -> PlatformLabs.render(panel, id)
            in InteractionLabs.IDS -> InteractionLabs.render(panel, id)
            in HomeLinkageLab.IDS -> HomeLinkageLab.render(panel, id)
            ContactIndexLab.ID -> ContactIndexLab.render(panel)
            else -> return false
        }
        return true
    }
}
