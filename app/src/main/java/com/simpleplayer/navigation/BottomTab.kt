package com.simpleplayer.navigation

import androidx.navigation3.runtime.NavKey
import com.simpleplayer.R
import com.simpleplayer.search.R as SearchR
import com.simpleplayer.navigation.routes.Library
import com.simpleplayer.navigation.routes.Profile
import com.simpleplayer.navigation.routes.TrackList

enum class BottomTab(val route: NavKey, val label: Int, val icon: Int) {
    Search(TrackList, SearchR.string.search, SearchR.drawable.ic_search),
    LibraryTab(Library, R.string.library, R.drawable.ic_library_music),
    ProfileTab(Profile, R.string.profile, R.drawable.ic_person)
}
