/**
 * SPDX-FileCopyrightText: (c) 2026 Liferay, Inc. https://liferay.com
 * SPDX-License-Identifier: LGPL-2.1-or-later OR LicenseRef-Liferay-DXP-EULA-2.0.0-2023-06
 */

package com.liferay.digital.sales.room.web.internal.model.listener.test;

import com.liferay.account.model.AccountEntry;
import com.liferay.account.service.AccountEntryLocalService;
import com.liferay.account.service.AccountEntryUserRelLocalService;
import com.liferay.arquillian.extension.junit.bridge.junit.Arquillian;
import com.liferay.digital.sales.room.constants.DSRTicketConstants;
import com.liferay.petra.string.StringBundler;
import com.liferay.petra.string.StringPool;
import com.liferay.portal.kernel.json.JSONUtil;
import com.liferay.portal.kernel.model.Group;
import com.liferay.portal.kernel.model.Role;
import com.liferay.portal.kernel.model.Ticket;
import com.liferay.portal.kernel.model.User;
import com.liferay.portal.kernel.service.RoleLocalService;
import com.liferay.portal.kernel.service.ServiceContext;
import com.liferay.portal.kernel.service.TicketLocalService;
import com.liferay.portal.kernel.service.UserGroupRoleLocalService;
import com.liferay.portal.kernel.service.UserLocalService;
import com.liferay.portal.kernel.test.rule.AggregateTestRule;
import com.liferay.portal.kernel.test.util.GroupTestUtil;
import com.liferay.portal.kernel.test.util.RandomTestUtil;
import com.liferay.portal.kernel.test.util.ServiceContextTestUtil;
import com.liferay.portal.kernel.test.util.TestPropsValues;
import com.liferay.portal.kernel.test.util.UserTestUtil;
import com.liferay.portal.kernel.util.ListUtil;
import com.liferay.portal.kernel.util.LocaleUtil;
import com.liferay.portal.kernel.util.StringUtil;
import com.liferay.portal.test.log.LogCapture;
import com.liferay.portal.test.log.LogEntry;
import com.liferay.portal.test.log.LoggerTestUtil;
import com.liferay.portal.test.rule.Inject;
import com.liferay.portal.test.rule.LiferayIntegrationTestRule;
import com.liferay.portal.test.rule.PermissionCheckerMethodTestRule;

import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.Assert;
import org.junit.ClassRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * @author Brian I. Kim
 */
@RunWith(Arquillian.class)
public class UserModelListenerTest {

	@ClassRule
	@Rule
	public static final AggregateTestRule aggregateTestRule =
		new AggregateTestRule(
			new LiferayIntegrationTestRule(),
			PermissionCheckerMethodTestRule.INSTANCE);

	@Test
	public void testOnAfterCreate() throws Exception {
		_testOnAfterCreate();
		_testOnAfterCreateWithNonexistentRole();
	}

	private void _testOnAfterCreate() throws Exception {
		String emailAddress = StringUtil.lowerCase(
			RandomTestUtil.randomString() + "@liferay.com");
		Group expiredGroup = GroupTestUtil.addGroup();

		_ticketLocalService.addTicket(
			TestPropsValues.getCompanyId(), Group.class.getName(),
			expiredGroup.getGroupId(), DSRTicketConstants.TYPE_INVITE_MEMBER,
			emailAddress,
			JSONUtil.put(
				"emailAddress", emailAddress
			).toString(),
			new Date(System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1)),
			new ServiceContext());

		AccountEntry accountEntry = _accountEntryLocalService.addAccountEntry(
			StringPool.BLANK, TestPropsValues.getUserId(), 0,
			RandomTestUtil.randomString(), RandomTestUtil.randomString(), null,
			RandomTestUtil.randomString() + "@liferay.com", null, null,
			"business", 1, ServiceContextTestUtil.getServiceContext());
		Group group = GroupTestUtil.addGroup();
		Role role = _roleLocalService.getRole(
			TestPropsValues.getCompanyId(), "Site Administrator");

		Ticket ticket = _ticketLocalService.addTicket(
			TestPropsValues.getCompanyId(), Group.class.getName(),
			group.getGroupId(), DSRTicketConstants.TYPE_INVITE_MEMBER,
			emailAddress,
			JSONUtil.put(
				"accountEntryId", accountEntry.getAccountEntryId()
			).put(
				"emailAddress", emailAddress
			).put(
				"membershipExpirationDate",
				System.currentTimeMillis() + TimeUnit.DAYS.toMillis(7)
			).put(
				"roleKey", role.getName()
			).toString(),
			new Date(System.currentTimeMillis() + TimeUnit.HOURS.toMillis(48)),
			new ServiceContext());

		User user = UserTestUtil.addUser(
			TestPropsValues.getCompanyId(), TestPropsValues.getUserId(), "test",
			emailAddress, RandomTestUtil.randomString(),
			LocaleUtil.getDefault(), RandomTestUtil.randomString(),
			RandomTestUtil.randomString(), null,
			ServiceContextTestUtil.getServiceContext());

		Assert.assertFalse(
			_userLocalService.hasGroupUser(
				expiredGroup.getGroupId(), user.getUserId()));

		Assert.assertNull(
			_ticketLocalService.fetchTicket(ticket.getTicketId()));
		Assert.assertTrue(
			_accountEntryUserRelLocalService.hasAccountEntryUserRel(
				accountEntry.getAccountEntryId(), user.getUserId()));
		Assert.assertTrue(
			ListUtil.isNotEmpty(
				_ticketLocalService.getTickets(
					TestPropsValues.getCompanyId(), Group.class.getName(),
					group.getGroupId(),
					DSRTicketConstants.TYPE_EXPIRE_MEMBERSHIP)));
		Assert.assertTrue(
			_userLocalService.hasGroupUser(
				group.getGroupId(), user.getUserId()));
		Assert.assertTrue(
			ListUtil.exists(
				_userGroupRoleLocalService.getUserGroupRoles(
					user.getUserId(), group.getGroupId()),
				userGroupRole ->
					role.getRoleId() == userGroupRole.getRoleId()));
	}

	private void _testOnAfterCreateWithNonexistentRole() throws Exception {
		String emailAddress = StringUtil.lowerCase(
			RandomTestUtil.randomString() + "@liferay.com");
		Group group = GroupTestUtil.addGroup();

		_ticketLocalService.addTicket(
			TestPropsValues.getCompanyId(), Group.class.getName(),
			group.getGroupId(), DSRTicketConstants.TYPE_INVITE_MEMBER,
			emailAddress,
			JSONUtil.put(
				"emailAddress", emailAddress
			).put(
				"roleKey", RandomTestUtil.randomString()
			).toString(),
			new Date(System.currentTimeMillis() + TimeUnit.HOURS.toMillis(48)),
			new ServiceContext());

		try (LogCapture logCapture = LoggerTestUtil.configureLog4JLogger(
				"com.liferay.digital.sales.room.web.internal.model.listener." +
					"UserModelListener",
				LoggerTestUtil.WARN)) {

			User user = UserTestUtil.addUser(
				TestPropsValues.getCompanyId(), TestPropsValues.getUserId(),
				"test", emailAddress, RandomTestUtil.randomString(),
				LocaleUtil.getDefault(), RandomTestUtil.randomString(),
				RandomTestUtil.randomString(), null,
				ServiceContextTestUtil.getServiceContext());

			List<LogEntry> logEntries = logCapture.getLogEntries();

			LogEntry logEntry = logEntries.get(0);

			Assert.assertEquals(
				StringBundler.concat(
					"Unable to add user ", user.getUserId(), " to group ",
					group.getGroupId()),
				logEntry.getMessage());

			Assert.assertEquals(logEntries.toString(), 1, logEntries.size());

			Assert.assertFalse(
				_userLocalService.hasGroupUser(
					group.getGroupId(), user.getUserId()));
		}
	}

	@Inject
	private AccountEntryLocalService _accountEntryLocalService;

	@Inject
	private AccountEntryUserRelLocalService _accountEntryUserRelLocalService;

	@Inject
	private RoleLocalService _roleLocalService;

	@Inject
	private TicketLocalService _ticketLocalService;

	@Inject
	private UserGroupRoleLocalService _userGroupRoleLocalService;

	@Inject
	private UserLocalService _userLocalService;

}