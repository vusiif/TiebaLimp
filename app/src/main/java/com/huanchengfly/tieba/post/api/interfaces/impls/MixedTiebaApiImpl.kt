package com.huanchengfly.tieba.post.api.interfaces.impls

import com.huanchengfly.tieba.post.api.interfaces.IExploreApi
import com.huanchengfly.tieba.post.api.interfaces.IForumApi
import com.huanchengfly.tieba.post.api.interfaces.ISearchAndMessageApi
import com.huanchengfly.tieba.post.api.interfaces.ITiebaApi
import com.huanchengfly.tieba.post.api.interfaces.IThreadApi
import com.huanchengfly.tieba.post.api.interfaces.IUserApi

/**
 * Facade that composes the domain-specific implementations into the unified [ITiebaApi].
 */
object MixedTiebaApiImpl :
    ITiebaApi,
    IForumApi by MixedForumApiImpl,
    IThreadApi by MixedThreadApiImpl,
    IUserApi by MixedUserApiImpl,
    IExploreApi by MixedExploreApiImpl,
    ISearchAndMessageApi by MixedSearchAndMessageApiImpl